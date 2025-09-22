package com.example.mas.config;

import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.model.ollama.OllamaStreamingChatModel;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 模型配置类
 * 配置LangChain4j的聊天模型Bean
 */
@Configuration
@EnableConfigurationProperties({OllamaProperties.class, ModelBehaviorProperties.class})
public class ModelsConfig {

    /**
     * 创建流式聊天语言模型Bean
     * 用于支持流式响应的聊天对话
     */
    @Bean
    public StreamingChatLanguageModel streamingChatLanguageModel(OllamaProperties props) {
        var builder = OllamaStreamingChatModel.builder()
                .baseUrl(props.getBaseUrl())
                .modelName(props.getModel());
        if (props.getTemperature() != null) {
            builder.temperature(props.getTemperature());
        }
        return builder.build();
    }

    /**
     * 创建标准聊天语言模型Bean
     * 用于普通的聊天对话交互
     */
    @Bean
    public ChatLanguageModel chatLanguageModel(OllamaProperties props) {
        var builder = OllamaChatModel.builder()
                .baseUrl(props.getBaseUrl())
                .modelName(props.getModel());
        if (props.getTemperature() != null) {
            builder.temperature(props.getTemperature());
        }
        return builder.build();
    }
}
