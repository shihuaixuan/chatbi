package com.tencent.supersonic.chat.server.memory;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * MemOS API 客户端 提供对外部 Python MemOS 服务的 HTTP 请求封装。 负责与 MemOS 进行通信以检索相似会话和保存新增会话记忆。
 */
@Slf4j
@Component
public class MemOSClient {

    @Autowired
    private MemOSConfig memOSConfig;

    private RestTemplate restTemplate = new RestTemplate();

    /**
     * 搜索相关的上下文记忆。
     *
     * @param query 用户当前的查询文本
     * @param userId 用户 ID标识
     * @param sessionId 会话 ID标识 (如 ChatId)
     * @param chatHistory 历史对话记录列表
     * @return MemOS 返回的记忆数据结果集，如果未启用或请求失败则返回 null
     */
    public Map<String, Object> searchMemories(String query, String userId, String sessionId,
            List<Map<String, String>> chatHistory) {
        if (!memOSConfig.isEnabled()) {
            return null;
        }
        String url = memOSConfig.getBaseUrl() + "/product/search";
        Map<String, Object> payload = new HashMap<>();
        payload.put("query", query);
        payload.put("user_id", userId);
        payload.put("session_id", sessionId);

        // --- 核心检索控制 ---
        payload.put("search_memory_type", memOSConfig.getSearchMemoryType());
        payload.put("top_k", memOSConfig.getTopK());
        payload.put("mode", memOSConfig.getMode());
        payload.put("dedup", memOSConfig.getDedup());
        payload.put("relativity", memOSConfig.getRelativity());
        payload.put("threshold", memOSConfig.getThreshold());
        payload.put("internet_search", memOSConfig.isInternetSearch());

        // --- 多类别召回控制 ---
        payload.put("include_preference", memOSConfig.isIncludePreference());
        payload.put("pref_top_k", memOSConfig.getPrefTopK());
        payload.put("search_tool_memory", memOSConfig.isSearchToolMemory());
        payload.put("tool_mem_top_k", memOSConfig.getToolMemTopK());
        payload.put("include_skill_memory", memOSConfig.isIncludeSkillMemory());
        payload.put("skill_mem_top_k", memOSConfig.getSkillMemTopK());

        // 使用明确的 readable_cube_ids，同时搜索用户私人魔方及默认全局魔方
        payload.put("readable_cube_ids", java.util.Arrays.asList(userId, "default"));

        if (chatHistory != null && !chatHistory.isEmpty()) {
            payload.put("chat_history", chatHistory);
        }

        return postRequest(url, payload);
    }

    /**
     * 将一段对话内容添加到 MemOS 中进行记忆持久化。
     *
     * @param userId 用户 ID标识
     * @param sessionId 会话 ID标识 (如 ChatId)
     * @param messages 包含角色(role)和内容(content)的对话消息列表
     * @param customTags 自定义的类别或意图标签列表 (无则传 null)
     * @param info 附加的元数据键值对 (如 SchemaID, Metrics等，无则传 null)
     * @return MemOS 响应的结果，如果未启用或请求失败则返回 null
     */
    public Map<String, Object> addMemories(String userId, String sessionId,
            List<Map<String, String>> messages, List<String> customTags, Map<String, Object> info) {
        if (!memOSConfig.isEnabled()) {
            return null;
        }
        String url = memOSConfig.getBaseUrl() + "/product/add";
        Map<String, Object> payload = new HashMap<>();
        payload.put("user_id", userId);
        payload.put("session_id", sessionId);
        payload.put("project_id", "supersonic");
        payload.put("writable_cube_ids", java.util.Collections.singletonList(userId));
        payload.put("messages", messages);
        payload.put("async_mode", "async");
        payload.put("mode", memOSConfig.getMode());

        if (customTags != null && !customTags.isEmpty()) {
            payload.put("custom_tags", customTags);
        }

        if (info != null && !info.isEmpty()) {
            payload.put("info", info);
        }

        return postRequest(url, payload);
    }

    /**
     * 执行底层的 HTTP POST 请求
     *
     * @param url 请求的完整 URL
     * @param payload 请求的主体数据
     * @return 响应体解析出的 Map 对象
     */
    private Map<String, Object> postRequest(String url, Map<String, Object> payload) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(payload, headers);
            ResponseEntity<Map> response = restTemplate.postForEntity(url, request, Map.class);
            return response.getBody();
        } catch (Exception e) {
            log.error("MemOS Request error for URL {}: {}", url, e.getMessage());
            return null;
        }
    }
}
