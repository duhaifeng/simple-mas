package com.example.mas.agent;

import com.example.mas.config.OllamaProperties;
import com.example.mas.config.ModelBehaviorProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.springframework.stereotype.Service;

/**
 * 判断服务
 * 负责评估任务执行结果是否满足要求，使用AI模型进行智能判断
 */
@Service
public class JudgeService {

    private final ChatLanguageModel model;
    private final OllamaProperties props;
    private final ModelBehaviorProperties behavior;
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * 构造函数
     */
    public JudgeService(ChatLanguageModel model, OllamaProperties props, ModelBehaviorProperties behavior) {
        this.model = model;
        this.props = props;
        this.behavior = behavior;
    }

    /**
     * 判断任务执行结果是否满足要求
     */
    public Result judge(String task, String answer) {
        return judge(task, answer, this.model);
    }

    /**
     * 使用指定模型判断任务执行结果是否满足要求
     */
    public Result judge(String task, String answer, ChatLanguageModel modelOverride) {
        String sys = behavior.getSystemPromptPrefix() + behavior.getJudgeSystem();
        sys = com.example.mas.util.ModelPromptUtil.addNoThinkToSystem(sys, props.getModel(), behavior.isQwenNoThinkEnabled(), behavior.getQwenNoThinkToken());
        String prompt = (sys + "\n" + "Task: %s\nAnswer: %s\n" +
                "Return JSON ONLY: {\"satisfied\": true|false, \"reason\": string}. Reason must be in Chinese. " +
                "Do not include markdown/code fences or commentary.\n" +
                "语言要求：reason 用中文，且仅返回一个 JSON 对象，不要额外文字。")
                .formatted(task, answer);
        String out = modelOverride.generate(prompt);
        JsonNode n = com.example.mas.util.JsonUtils.parseJsonSafe(out);
        if (n.isMissingNode() || n.isEmpty()) {
            return new Result(false, "Failed to parse judge output: empty or invalid");
        }
        boolean sat = n.path("satisfied").asBoolean(false);
        String reason = n.path("reason").asText("");
        // if missing fields, provide minimal reason
        if (reason == null || reason.isBlank()) {
            reason = "No reason provided by model";
        }
        return new Result(sat, reason);
    }

    /**
     * 判断结果记录
     */
    public record Result(boolean satisfied, String reason) {}
}
