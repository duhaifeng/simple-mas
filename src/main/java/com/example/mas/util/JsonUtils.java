package com.example.mas.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utility to robustly extract and parse JSON from LLM outputs that may contain
 * markdown fences, leading/trailing commentary, BOM, or minor syntax issues like trailing commas.
 */
public final class JsonUtils {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Pattern CODE_FENCE = Pattern.compile("(?s)```(?:json|JSON)?\\s*(.*?)\\s*```");

    /**
     * 私有构造函数，防止实例化
     */
    private JsonUtils() {}

    /**
     * 安全解析JSON字符串为JsonNode
     * 处理包含markdown代码块、注释等格式的LLM输出
     */
    public static JsonNode parseJsonSafe(String raw) {
        if (raw == null) return MAPPER.createObjectNode();
        String cleaned = clean(raw);
        try {
            return MAPPER.readTree(cleaned);
        } catch (Exception ignored) { }

        // Last resort: try extracting a balanced JSON slice and parse again
        String slice = extractFirstJsonSlice(cleaned);
        try {
            return MAPPER.readTree(slice);
        } catch (Exception e) {
            return MAPPER.createObjectNode();
        }
    }

    /**
     * 安全解析JSON字符串为指定类型对象
     * 支持fallback机制处理解析失败的情况
     */
    public static <T> T parseJsonSafe(String raw, Class<T> type, Supplier<T> fallback) {
        Objects.requireNonNull(type, "type");
        String cleaned = clean(raw);
        try {
            return MAPPER.readValue(cleaned, type);
        } catch (Exception ignored) { }
        try {
            String slice = extractFirstJsonSlice(cleaned);
            return MAPPER.readValue(slice, type);
        } catch (Exception ignored) { }
        return fallback == null ? null : fallback.get();
    }

    /**
     * 清理和规范化JSON字符串
     * 移除BOM、markdown代码块、智能引号等干扰字符
     */
    private static String clean(String s) {
        if (s == null) return "{}";
        String t = s.strip();
        // Remove BOM if present
        if (!t.isEmpty() && t.charAt(0) == '\uFEFF') t = t.substring(1);

        // Unwrap markdown code fence ```json ... ```
        Matcher m = CODE_FENCE.matcher(t);
        if (m.find()) {
            t = m.group(1);
        }

        // If extra commentary surrounds JSON, try to take the first balanced JSON slice
        t = extractFirstJsonSlice(t);

        // Normalize smart/fullwidth quotes to ASCII
        t = t
                .replace('“', '"')
                .replace('”', '"')
                .replace('‘', (char) 39)
                .replace('’', (char) 39)
                .replace('＂', '"')
                .replace('＇', (char) 39);

        // Remove trailing commas before } or ]
        t = t.replaceAll(",\\s*(?=[}\\]])", "");

        return t.strip();
    }

    /**
     * 从字符串中提取第一个完整的JSON片段
     * 支持对象{}和数组[]格式
     */
    private static String extractFirstJsonSlice(String s) {
        if (s == null) return "{}";
        int obj = s.indexOf('{');
        int arr = s.indexOf('[');
        int start;
        char open, close;
        if (obj == -1 && arr == -1) return s; // nothing to extract
        if (obj == -1 || (arr != -1 && arr < obj)) {
            start = arr; open = '['; close = ']';
        } else {
            start = obj; open = '{'; close = '}';
        }

        int end = findBalancedEnd(s, start, open, close);
        if (end != -1) {
            return s.substring(start, end + 1);
        }
        // fallback: trim to last closing brace/bracket of that type
        int last = s.lastIndexOf(close);
        if (last > start) {
            return s.substring(start, last + 1);
        }
        return s.substring(start);
    }

    /**
     * 查找平衡的结束位置
     * 正确处理字符串内的引号和转义字符
     */
    private static int findBalancedEnd(String s, int start, char open, char close) {
        int depth = 0;
        boolean inString = false;
        char quote = '\0';
        boolean escape = false;
        for (int i = start; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inString) {
                if (escape) {
                    escape = false;
                } else if (c == '\\') {
                    escape = true;
                } else if (c == quote) {
                    inString = false;
                }
                continue;
            }

            if (c == '"' || c == (char) 39) {
                inString = true;
                quote = c;
                continue;
            }
            if (c == open) depth++;
            else if (c == close) {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }
}
