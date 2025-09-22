package com.example.mas.util;

/**
 * 模型提示词工具类
 * 提供模型提示词处理的相关功能，包括添加no_think指令等
 */
public final class ModelPromptUtil {

    private static final String NO_THINK_SUFFIX = " /no_think";

    /**
     * 私有构造函数，防止实例化
     */
    private ModelPromptUtil() {}

    /**
     * 为提示词添加no_think指令
     */
    public static String addNoThink(String prompt) {
        if (prompt == null || prompt.isBlank()) return NO_THINK_SUFFIX.trim();
        // Avoid duplicate suffix if already present (case-sensitive as it's a directive)
        String p = prompt.trim();
        if (p.endsWith(NO_THINK_SUFFIX)) return prompt;
        return prompt + NO_THINK_SUFFIX;
    }

    /**
     * 判断是否为Qwen模型
     */
    public static boolean isQwenModel(String modelName) {
        if (modelName == null) return false;
        String m = modelName.toLowerCase();
        return m.contains("qwen");
    }

    /**
     * 为系统提示词添加no_think指令
     */
    public static String addNoThinkToSystem(String systemPrompt, String modelName) {
        return addNoThinkToSystem(systemPrompt, modelName, true, NO_THINK_SUFFIX.trim());
    }

    /**
     * 为系统提示词添加no_think指令
     */
    public static String addNoThinkToSystem(String systemPrompt, String modelName, boolean enabled, String token) {
        if (!enabled || !isQwenModel(modelName)) return systemPrompt == null ? "" : systemPrompt;
        String sys = systemPrompt == null ? "" : systemPrompt;
        String suffix = token == null || token.isBlank() ? NO_THINK_SUFFIX.trim() : (token.startsWith(" ") ? token : (" " + token));
        if (sys.endsWith(suffix)) return sys;
        if (sys.isBlank()) return suffix.trim();
        return sys + suffix;
    }
}
