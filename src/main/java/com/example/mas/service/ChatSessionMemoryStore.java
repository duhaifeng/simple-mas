package com.example.mas.service;

import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 聊天会话内存存储服务
 * 管理不同会话的聊天记忆，提供会话级别的消息历史存储和管理功能
 */
@Service
public class ChatSessionMemoryStore {

    private final Map<String, MessageWindowChatMemory> memories = new ConcurrentHashMap<>();
    private final int windowMessages = 20;

    /**
     * 获取指定会话的聊天记忆
     * 如果会话不存在则创建新的记忆实例
     */
    public MessageWindowChatMemory get(String sessionId) {
        return memories.computeIfAbsent(sessionId, id -> MessageWindowChatMemory.withMaxMessages(windowMessages));
    }

    /**
     * 清除指定会话的聊天记忆
     */
    public void clear(String sessionId) {
        memories.remove(sessionId);
    }
}
