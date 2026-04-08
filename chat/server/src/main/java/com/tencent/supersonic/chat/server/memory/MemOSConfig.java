package com.tencent.supersonic.chat.server.memory;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * MemOS 配置类 用于读取和管理与 MemOS 服务交互的各项配置参数。 配置项前缀为 "memos"，可通过 application.properties 或 application.yml
 * 进行配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "memos")
public class MemOSConfig {

    /**
     * 是否启用 MemOS 记忆模块
     */
    private boolean enabled = false;

    /**
     * MemOS 服务的接口根地址 (Base URL)
     */
    private String baseUrl = "http://localhost:8000";

    /**
     * 查询时召回的相关记忆最大数量 (Top-K)
     */
    private int topK = 5;

    /**
     * 查询的记忆类型，默认可以配置为 "All"，这样能检索到 SkillMemory、UserMemory 和 WorkingMemory
     */
    private String searchMemoryType = "All";

    // --- 高级检索参数扩展 ---

    /**
     * 搜索模式: "fast" (向量) 或 "deep" (大模型推理)
     */
    private String mode = "fast";

    /**
     * 去重策略: "mmr" (Maximal Marginal Relevance) 保障多样性, "sim" (余弦相似度)
     */
    private String dedup = "mmr";

    /**
     * 向量相似度过滤阈值，设为 0 表示交由大模型后置过滤，默认 0.0
     */
    private double relativity = 0.0;

    /**
     * 是否包含用户偏好记忆 (PreferenceMemory)
     */
    private boolean includePreference = true;

    /**
     * 检索的偏好记忆最大数量
     */
    private int prefTopK = 6;

    /**
     * 是否包含工具流转记忆 (ToolMemory)
     */
    private boolean searchToolMemory = true;

    /**
     * 检索的工具记忆最大数量
     */
    private int toolMemTopK = 6;

    /**
     * 是否包含特定技能知识记忆 (SkillMemory)
     */
    private boolean includeSkillMemory = true;

    /**
     * 检索的技能记忆最大数量
     */
    private int skillMemTopK = 3;

    /**
     * 是否开启兜底网络搜索
     */
    private boolean internetSearch = false;

    /**
     * 备用底层过滤阈值
     */
    private double threshold = 0.0;
}
