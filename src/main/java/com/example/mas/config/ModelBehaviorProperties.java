package com.example.mas.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "model.behavior")
public class ModelBehaviorProperties {

    private String systemPromptPrefix = "";
    private boolean qwenNoThinkEnabled = true;
    private String qwenNoThinkToken = "/no_think";

    private String assistantSystem = "你是一名有帮助且专业的智能助手。";
    private String reactDeciderSystem = "你是一名采用 ReAct 策略的智能体，负责根据上下文决定下一步动作。";
    private String reflectorSystem = "你是一名严谨的审思者，会基于观察进行简短反思并决定继续、重试或结束。";
    private String judgeSystem = "你是一名严格的评审者，只根据事实与结果进行判断。";

    public String getSystemPromptPrefix() { return systemPromptPrefix; }
    public void setSystemPromptPrefix(String systemPromptPrefix) { this.systemPromptPrefix = systemPromptPrefix; }

    public boolean isQwenNoThinkEnabled() { return qwenNoThinkEnabled; }
    public void setQwenNoThinkEnabled(boolean qwenNoThinkEnabled) { this.qwenNoThinkEnabled = qwenNoThinkEnabled; }

    public String getQwenNoThinkToken() { return qwenNoThinkToken; }
    public void setQwenNoThinkToken(String qwenNoThinkToken) { this.qwenNoThinkToken = qwenNoThinkToken; }

    public String getAssistantSystem() { return assistantSystem; }
    public void setAssistantSystem(String assistantSystem) { this.assistantSystem = assistantSystem; }

    public String getReactDeciderSystem() { return reactDeciderSystem; }
    public void setReactDeciderSystem(String reactDeciderSystem) { this.reactDeciderSystem = reactDeciderSystem; }

    public String getReflectorSystem() { return reflectorSystem; }
    public void setReflectorSystem(String reflectorSystem) { this.reflectorSystem = reflectorSystem; }

    public String getJudgeSystem() { return judgeSystem; }
    public void setJudgeSystem(String judgeSystem) { this.judgeSystem = judgeSystem; }
}
