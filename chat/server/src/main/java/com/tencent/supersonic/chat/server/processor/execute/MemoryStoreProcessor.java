package com.tencent.supersonic.chat.server.processor.execute;

import com.tencent.supersonic.chat.api.pojo.response.QueryResult;
import com.tencent.supersonic.chat.server.memory.MemOSClient;
import com.tencent.supersonic.chat.server.pojo.ExecuteContext;
import com.tencent.supersonic.common.util.ContextUtils;
import com.tencent.supersonic.headless.api.pojo.response.QueryState;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 记忆存入处理器 作为 ExecuteResultProcessor 的核心实现之一，在查询流水线最末端（SQL 生成及查数成功后）触发。 主要职责是将本轮成功的用户问题和由大模型生成的最终
 * SQL 语句，封装发送给 MemOS 归档。 这些被归档的数据将作为下一轮及以后跨越多轮问答意图重写 (Query Rewrite) 的强大记忆燃料。
 */
@Slf4j
public class MemoryStoreProcessor implements ExecuteResultProcessor {

    /**
     * 判断当前上下文是否需要处理 - 规则：仅当查询响应非空，且最终查询构建或执行状态为成功 (SUCCESS) 时，才具备沉淀为记忆的价值。
     */
    @Override
    public boolean accept(ExecuteContext executeContext) {
        QueryResult response = executeContext.getResponse();
        boolean accepted = response != null && QueryState.SUCCESS.equals(response.getQueryState());
        log.info("MemoryStoreProcessor accept evaluated: {} (response state: {})", accepted,
                response != null ? response.getQueryState() : "null");
        return accepted;
    }

    /**
     * 触发异步处理 - 使用 CompletableFuture.runAsync 进行后台异步提交，确保调用 MemOS 的网络耗时不阻塞对用户前端界面的及时返回。
     */
    @Override
    public void process(ExecuteContext executeContext) {
        CompletableFuture.runAsync(() -> doProcess(executeContext));
    }

    /**
     * 实际执行保存记忆到 MemOS 的核心业务逻辑 - 从上下文中提取 UserId, SessionId, 以及 User 的提问内容 (question) 和对应的系统回答
     * (answerSql)。 - 组装为包含 role:user 和 role:assistant 的标准对话消息列表格式，经由 HTTP 客户端下发保存。
     */
    private void doProcess(ExecuteContext executeContext) {
        log.info("MemoryStoreProcessor doProcess triggered.");
        try {
            MemOSClient memOSClient = ContextUtils.getBean(MemOSClient.class);
            if (memOSClient == null) {
                log.warn("MemOSClient bean is null in ContextUtils, skipping save.");
                return;
            }

            String userId = executeContext.getRequest().getUser() != null
                    ? executeContext.getRequest().getUser().getName()
                    : "default";
            String sessionId = String.valueOf(executeContext.getRequest().getChatId());
            String question = executeContext.getRequest().getQueryText();
            String answerSql = executeContext.getResponse().getQuerySql();

            if (question == null || answerSql == null || answerSql.isEmpty()) {
                log.warn(
                        "Question or answerSql is empty, skipping save. question: {}, answerSql: {}",
                        question, answerSql);
                return;
            }

            // --- 提取对话内容 ---
            List<Map<String, String>> messages = new ArrayList<>();
            Map<String, String> userMessage = new HashMap<>();
            userMessage.put("role", "user");
            userMessage.put("content", question);
            messages.add(userMessage);

            Map<String, String> assistantMessage = new HashMap<>();
            assistantMessage.put("role", "assistant");
            assistantMessage.put("content", "Generated SQL:\n" + answerSql);
            messages.add(assistantMessage);

            // --- 提取意图解析元数据 ---
            List<String> customTags = new ArrayList<>();
            Map<String, Object> info = new HashMap<>();

            com.tencent.supersonic.headless.api.pojo.SemanticParseInfo parseInfo =
                    executeContext.getParseInfo();
            if (parseInfo != null) {
                if (parseInfo.getDataSetId() != null) {
                    info.put("dataSetId", parseInfo.getDataSetId());
                }

                // 将本次查询使用到的所有实体名词和维度名词作为 custom_tags (辅助检索增强)
                if (parseInfo.getDimensions() != null) {
                    parseInfo.getDimensions().forEach(d -> {
                        if (d.getName() != null)
                            customTags.add(d.getName());
                    });
                }

                // 将本次查询使用到的所有指标放置 info 中
                if (parseInfo.getMetrics() != null && !parseInfo.getMetrics().isEmpty()) {
                    List<String> metricNames = new ArrayList<>();
                    parseInfo.getMetrics().forEach(m -> {
                        if (m.getName() != null)
                            metricNames.add(m.getName());
                    });
                    info.put("metrics", metricNames);
                }
            }

            memOSClient.addMemories(userId, sessionId, messages, customTags, info);
            log.info(
                    "Saved conversational memory to MemOS for user: {} session: {} with tags: {} and info size: {}",
                    userId, sessionId, customTags, info.size());
        } catch (Exception e) {
            log.error("Failed to save memory to MemOS", e);
        }
    }
}
