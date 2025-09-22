package com.example.mas.agent;

import com.example.mas.agent.dto.Plan;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.springframework.stereotype.Service;

/**
 * 规划服务
 * 负责根据任务生成执行计划，将复杂任务分解为可执行的步骤
 */
@Service
public class PlannerService {

    private final ChatLanguageModel model;
    private final ObjectMapper mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /**
     * 构造函数
     */
    public PlannerService(ChatLanguageModel model) {
        this.model = model;
    }

    /**
     * 根据任务生成执行计划
     */
    public Plan makePlan(String task) {
        return makePlan(task, this.model, null);
    }

    /**
     * 使用指定模型和系统提示词生成执行计划
     */
    public Plan makePlan(String task, ChatLanguageModel modelOverride, String systemPrompt) {
        String sys = systemPrompt == null || systemPrompt.isBlank() ? "You are a planning assistant." : systemPrompt;
        String prompt = sys + "\n" +
                "Task: " + task + "\n" +
                "Return a strict JSON with fields: rationale (string) and steps (array of {id:number, description:string}).\n" +
                "Rules: respond in Chinese for all natural-language fields (rationale and steps[].description). 3-7 concise steps. " +
                "Return ONLY a single JSON object; no markdown, no code fences, no extra text.\n" +
                "请使用中文撰写 rationale 和每个步骤的 description，仅返回一个 JSON 对象，不要包含多余文字。";
        String json = modelOverride.generate(prompt);
        try {
            // robust parse & repair
            return com.example.mas.util.JsonUtils.parseJsonSafe(json, Plan.class, () -> null);
        } catch (Exception ignored) { }
        // fallback minimal plan
        Plan fallback = new Plan();
        fallback.rationale = "Failed to parse model output; creating a minimal single-step plan.";
        fallback.steps = java.util.List.of(step(1, task));
        return fallback;
    }

    /**
     * 创建计划步骤
     */
    private static com.example.mas.agent.dto.PlanStep step(int id, String desc) {
        var s = new com.example.mas.agent.dto.PlanStep();
        s.id = id; s.description = desc; return s;
    }
}
