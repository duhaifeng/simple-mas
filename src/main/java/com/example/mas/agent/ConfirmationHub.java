package com.example.mas.agent;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 确认中心组件
 * 管理异步确认操作的等待和响应机制
 */
@Component
public class ConfirmationHub {
    private final Map<String, CompletableFuture<Boolean>> pending = new ConcurrentHashMap<>();

    /**
     * 创建新的确认令牌
     * 生成一个唯一的确认令牌并创建对应的等待Future
     */
    public String create() {
        String token = UUID.randomUUID().toString();
        pending.put(token, new CompletableFuture<>());
        return token;
    }

    /**
     * 解决确认请求
     * 完成指定令牌对应的确认操作
     */
    public void resolve(String token, boolean allow) {
        var f = pending.remove(token);
        if (f != null) {
            f.complete(allow);
        }
    }

    /**
     * 等待确认结果
     * 在指定时间内等待确认操作的完成
     */
    public boolean await(String token, long timeoutMs) throws InterruptedException {
        var f = pending.get(token);
        if (f == null) return false;
        try {
            Boolean v = f.get(timeoutMs, TimeUnit.MILLISECONDS);
            return Boolean.TRUE.equals(v);
        } catch (Exception e) {
            pending.remove(token);
            return false;
        }
    }
}
