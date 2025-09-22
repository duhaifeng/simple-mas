package com.example.mas.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Ollama模型配置属性类
 * 用于配置Ollama模型服务的连接参数
 */
@ConfigurationProperties(prefix = "ollama")
public class OllamaProperties {

    private String baseUrl = "http://127.0.0.1:11434";
    private String model = "qwen3:14b";
    private Double temperature; // nullable; use model default when null

    /**
     * 获取Ollama服务的基础URL
     */
    public String getBaseUrl() {
        return baseUrl;
    }

    /**
     * 设置Ollama服务的基础URL
     */
    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    /**
     * 获取使用的模型名称
     */
    public String getModel() {
        return model;
    }

    /**
     * 设置使用的模型名称
     */
    public void setModel(String model) {
        this.model = model;
    }

    /**
     * 获取模型的温度参数
     */
    public Double getTemperature() {
        return temperature;
    }

    /**
     * 设置模型的温度参数
     */
    public void setTemperature(Double temperature) {
        this.temperature = temperature;
    }
}

