package com.example.mas.agent;

import com.example.mas.agent.dto.Plan;
import com.example.mas.agent.dto.PlanStep;
import com.example.mas.config.OllamaProperties;
import com.example.mas.config.ModelBehaviorProperties;
import com.example.mas.tools.FileToolService;
import com.example.mas.tools.ShellToolService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.*;

/**
 * Agent编排器
 * 负责协调多个Agent的工作流程，使用ReAct模式执行复杂任务
 * 包括任务规划、步骤执行、反思判断和结果输出等功能
 */
@Service
public class AgentOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(AgentOrchestrator.class);

    /**
     * 执行选项配置记录
     */
    public record Options(Set<String> allowedTools, Double temperature, String systemPrompt, boolean autoConfirmRisk) {}

    private static final Set<String> ALL_TOOLS = Set.of("file.list", "file.read", "file.write", "shell.exec");

    private final PlannerService planner;
    private final ChatLanguageModel model;
    private final FileToolService files;
    private final ShellToolService shell;
    private final JudgeService judge;
    private final ConfirmationHub confirmations;
    private final OllamaProperties props;
    private final ObjectMapper mapper = new ObjectMapper();
    private final ModelBehaviorProperties behavior;

    /**
     * 构造函数，注入所需的服务依赖
     */
    public AgentOrchestrator(PlannerService planner, ChatLanguageModel model,
                             FileToolService files, ShellToolService shell, JudgeService judge,
                             ConfirmationHub confirmations, OllamaProperties props, ModelBehaviorProperties behavior) {
        this.planner = planner;
        this.model = model;
        this.files = files;
        this.shell = shell;
        this.judge = judge;
        this.confirmations = confirmations;
        this.props = props;
        this.behavior = behavior;
    }

    /**
     * 执行任务，使用默认选项
     */
    public void run(String task, String sessionId, SseEmitter emitter) {
        run(task, sessionId, emitter, new Options(ALL_TOOLS, null, null, false));
    }

    /**
     * 执行任务的主要方法
     * 使用ReAct模式进行任务规划、执行和反思
     */
    public void run(String task, String sessionId, SseEmitter emitter, Options options) {
        // ==================== 初始化阶段 ====================
        // 创建原子布尔变量来跟踪SSE连接状态，确保线程安全
        final java.util.concurrent.atomic.AtomicBoolean closed = new java.util.concurrent.atomic.AtomicBoolean(false);
        
        // 设置SSE超时回调：当连接超时时自动关闭连接并记录日志
        emitter.onTimeout(() -> {
            if (!closed.getAndSet(true)) {
                log.warn("Agent SSE timeout");
                try { emitter.complete(); } catch (Exception ignored) {}
            }
        });
        
        // 设置SSE完成回调：当连接正常完成时更新状态并记录日志
        emitter.onCompletion(() -> {
            closed.set(true);
            log.info("Agent SSE completed");
        });
        
        try {
            // 确定允许使用的工具集合：如果未指定则使用所有工具，否则使用指定的工具
            Set<String> allowed = options.allowedTools() == null || options.allowedTools().isEmpty() ? ALL_TOOLS : options.allowedTools();
            // 根据温度参数获取当前使用的语言模型实例
            ChatLanguageModel m = currentModel(options.temperature());

            // ==================== 第一阶段：任务规划 (Planning) ====================
            // 构建规划器的系统提示词：优先使用用户自定义提示词，否则使用默认的ReAct决策系统提示词
            String plannerBase = (options.systemPrompt() == null || options.systemPrompt().isBlank())
                    ? behavior.getReactDeciderSystem() : options.systemPrompt();
            // 添加系统提示词前缀
            plannerBase = behavior.getSystemPromptPrefix() + plannerBase;
            // 为特定模型（如Qwen）添加"不思考"标记，优化推理过程
            String plannerSys = com.example.mas.util.ModelPromptUtil.addNoThinkToSystem(
                    plannerBase, props.getModel(), behavior.isQwenNoThinkEnabled(), behavior.getQwenNoThinkToken());
            
            // 调用规划服务生成任务执行计划
            Plan plan = planner.makePlan(task, m, plannerSys);
            // 通过SSE向前端发送计划信息
            sendEvent(emitter, closed, "plan", mapper.writeValueAsString(plan));

            // 初始化执行记录transcript，用于记录整个执行过程的上下文信息
            StringBuilder transcript = new StringBuilder();
            transcript.append("Task: ").append(task).append("\n");
            if (plan.rationale != null) transcript.append("Plan rationale: ").append(plan.rationale).append("\n");

            // ==================== 第二阶段：ReAct循环执行 ====================
            // 遍历计划中的每个步骤，使用ReAct模式（推理-行动-观察-反思）执行
            for (PlanStep step : plan.steps) {
                // 向前端发送当前执行步骤信息
                sendEvent(emitter, closed, "step", step.id + ": " + step.description);
                transcript.append("\nStep ").append(step.id).append(": ").append(step.description).append("\n");

                // ---------- 决策阶段 (Reasoning) ----------
                // 基于当前任务、计划、步骤和历史记录，让AI决定下一步行动
                String decision = decideAction(task, plan, step, transcript.toString(), allowed, options.systemPrompt(), m);
                JsonNode d = safeJson(decision);
                String thought = text(d, "thought");    // 提取AI的思考过程
                String action = text(d, "action");      // 提取AI决定的行动
                JsonNode args = d.path("args");         // 提取行动参数
                
                // 发送思考过程到前端，让用户了解AI的推理逻辑
                sendEvent(emitter, closed, "thought", thought);
                transcript.append("Thought: ").append(thought).append("\n");
                // 发送行动信息到前端
                sendEvent(emitter, closed, "action", action + (args.isMissingNode() ? "" : " " + args.toString()));

                // ---------- 工具权限检查 ----------
                // 确保AI选择的行动在允许的工具范围内，防止执行未授权的操作
                if (action != null && !action.equals("finalize") && !action.equals("no_action") && !allowed.contains(action)) {
                    String msg = "Action not allowed by settings: " + action;
                    sendEvent(emitter, closed, "observation", msg);
                    transcript.append("Observation: ").append(msg).append("\n");
                    continue; // 跳过此次循环，继续下一个步骤
                }

                // ---------- 行动执行阶段 (Acting) ----------
                // 执行AI决定的行动，并获取执行结果
                String observation = perform(action, args, emitter, options, closed);
                // 向前端发送观察结果（限制长度避免传输过大数据）
                sendEvent(emitter, closed, "observation", truncate(observation, 4000));
                // 将观察结果记录到transcript中（使用更短的长度节省内存）
                transcript.append("Observation: ").append(truncate(observation, 2000)).append("\n");

                // ---------- 反思阶段 (Reflection) ----------
                // 基于执行结果进行反思，决定是继续、重试还是完成
                String reflection = reflect(task, plan, step, transcript.toString(), options.systemPrompt(), m);
                JsonNode r = safeJson(reflection);
                String reflectionText = text(r, "reflection");  // 反思内容
                String decisionNext = text(r, "decision");      // 下一步决策：continue | retry | finalize
                
                // 发送反思结果到前端
                sendEvent(emitter, closed, "reflection", reflectionText + " (decision=" + decisionNext + ")");
                transcript.append("Reflection: ").append(reflectionText).append(" (decision=").append(decisionNext).append(")\n");

                // ---------- 重试逻辑处理 ----------
                // 如果反思结果是重试，则执行额外的重试行动
                if ("retry".equalsIgnoreCase(decisionNext)) {
                    // 检查是否有指定的重试行动
                    JsonNode nextAction = r.path("nextAction");
                    if (nextAction.isObject()) {
                        String a2 = text(nextAction, "action");
                        JsonNode args2 = nextAction.path("args");
                        // 发送重试行动信息
                        sendEvent(emitter, closed, "action", "retry: " + a2 + (args2.isMissingNode()?"":" "+args2.toString()));
                        // 执行重试行动
                        String obs2 = perform(a2, args2, emitter, options, closed);
                        // 发送重试观察结果
                        sendEvent(emitter, closed, "observation", truncate(obs2, 4000));
                        transcript.append("Observation(retry): ").append(truncate(obs2, 2000)).append("\n");
                    }
                }

                // ---------- 完成条件检查 ----------
                // 如果反思结果是完成，则跳出循环，结束步骤执行
                if ("finalize".equalsIgnoreCase(decisionNext)) {
                    break;
                }
            }

            // ==================== 第三阶段：生成最终答案 ====================
            // 基于整个执行过程的记录，生成对用户的最终回答
            String finalAnswer = finalizeAnswer(task, plan, transcript.toString(), options.systemPrompt(), m);
            sendEvent(emitter, closed, "result", finalAnswer);

            // ==================== 第四阶段：结果评判 ====================
            // 使用评判服务评估最终答案是否满足用户需求
            var verdict = judge.judge(task, finalAnswer, m);
            sendEvent(emitter, closed, "judge", (verdict.satisfied() ? "satisfied" : "not_satisfied") + ": " + verdict.reason());

            // ==================== 完成阶段 ====================
            // 如果连接仍然活跃，发送完成信号并关闭连接
            if (!closed.get()) {
                sendEvent(emitter, closed, "done", "[DONE]");
                try { emitter.complete(); } catch (Exception ignored) {}
                closed.set(true);
            }
        } catch (Exception e) {
            // ==================== 异常处理 ====================
            // 记录错误日志并向前端发送错误信息
            log.error("Agent error", e);
            sendEvent(emitter, closed, "error", String.valueOf(e.getMessage()));
            // 确保连接被正确关闭
            if (!closed.getAndSet(true)) {
                try { emitter.completeWithError(e); } catch (Exception ignored) {}
            }
        }
    }

    private ChatLanguageModel currentModel(Double temperatureOverride) {
        if (temperatureOverride == null) return this.model;
        var b = OllamaChatModel.builder().baseUrl(props.getBaseUrl()).modelName(props.getModel());
        b.temperature(temperatureOverride);
        return b.build();
    }

    private String decideAction(String task, Plan plan, PlanStep step, String transcript, Set<String> allowed,
                                String systemPrompt, ChatLanguageModel m) {
        String sys = systemPrompt == null || systemPrompt.isBlank() ? behavior.getReactDeciderSystem() : systemPrompt;
        sys = behavior.getSystemPromptPrefix() + sys;
        sys = com.example.mas.util.ModelPromptUtil.addNoThinkToSystem(sys, props.getModel(), behavior.isQwenNoThinkEnabled(), behavior.getQwenNoThinkToken());
        String toolsSpec = "You can use ONLY these tools with JSON args:" + buildToolsSpec(allowed) +
                "\nOr: finalize (no args), or no_action (no args).";
        String schema = "Respond with EXACTLY ONE JSON object: {\"thought\": string, \"action\": string, \"args\": object}. " +
                "The 'action' MUST be one of " + allowed + " or [\"finalize\", \"no_action\"]. " +
                "Language: write 'thought' in Chinese; keep 'action' value and key names as specified; commands/paths may remain original. " +
                "No markdown, no code fences, no extra text.\n" +
                "语言要求：自然语言描述（thought）用中文；action/键名按规范保留，命令和路径可原样。";

        String prompt = sys + "\n" +
                toolsSpec + "\n" +
                schema + "\n" +
                "Task: " + task + "\n" +
                "Current step: (" + step.id + ") " + step.description + "\n" +
                "Context so far (transcript):\n" + transcript + "\n" +
                "Think step-by-step and output JSON only (single line JSON object).";
        return m.generate(prompt);
    }

    private String reflect(String task, Plan plan, PlanStep step, String transcript, String systemPrompt, ChatLanguageModel m) {
        String sys = systemPrompt == null || systemPrompt.isBlank() ? behavior.getReflectorSystem() : systemPrompt;
        sys = behavior.getSystemPromptPrefix() + sys;
        sys = com.example.mas.util.ModelPromptUtil.addNoThinkToSystem(sys, props.getModel(), behavior.isQwenNoThinkEnabled(), behavior.getQwenNoThinkToken());
        String schema = "Respond with EXACTLY ONE JSON object: {\"reflection\": string, \"decision\": one of [\"continue\",\"retry\",\"finalize\"], \"nextAction\": {\"action\": string, \"args\": object } (optional when decision=retry)}. " +
                "Language: write 'reflection' in Chinese; keep 'decision' as the specified enum. No markdown, no code fences, no extra text.\n" +
                "语言要求：reflection 用中文；decision 只能为 continue/retry/finalize。";
        String prompt = sys + "\n" +
                schema + "\n" +
                "Task: " + task + "\n" +
                "Current step: (" + step.id + ") " + step.description + "\n" +
                "Transcript so far:\n" + transcript + "\n" +
                "Output JSON only.";
        return m.generate(prompt);
    }

    private String perform(String action, JsonNode args, SseEmitter emitter, Options options, java.util.concurrent.atomic.AtomicBoolean closed) {
        if (action == null) return "ERROR: action is null";
        try {
            return switch (action) {
                case "file.list" -> files.list(req(args, "path"));
                case "file.read" -> files.read(req(args, "path"));
                case "file.write" -> files.write(req(args, "path"), req(args, "content"), optBool(args, "append"));
                case "shell.exec" -> {
                    String command = req(args, "command");
                    if (ShellToolService.isHighRisk(command) && !options.autoConfirmRisk()) {
                        String token = confirmations.create();
                        sendEvent(emitter, closed, "confirm", "{\"token\":\""+token+"\",\"command\":\"" + escape(command) + "\"}");
                        boolean allowed = confirmations.await(token, 180_000); // 3 minutes
                        if (!allowed) {
                            yield "CANCELLED: high-risk command not confirmed";
                        }
                    }
                    String output = shell.exec(command);
                    yield output;
                }
                case "finalize" -> "Finalize requested";
                case "no_action" -> "No action taken";
                default -> "ERROR: unknown action: " + action;
            };
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
    }

    private String finalizeAnswer(String task, Plan plan, String transcript, String systemPrompt, ChatLanguageModel m) {
        String sys = systemPrompt == null || systemPrompt.isBlank() ? behavior.getAssistantSystem() : systemPrompt;
        sys = behavior.getSystemPromptPrefix() + sys;
        sys = com.example.mas.util.ModelPromptUtil.addNoThinkToSystem(sys, props.getModel(), behavior.isQwenNoThinkEnabled(), behavior.getQwenNoThinkToken());
        String prompt = sys + "\n" +
                "Given the user's task and the step-by-step transcript (plan, actions, observations), " +
                "compose a clear final answer for the user. If files were modified or commands run, summarize key results. " +
                "Answer in Chinese.\n\n" +
                "Task: " + task + "\n" +
                "Transcript:\n" + transcript;
        return m.generate(prompt);
    }

    private static String buildToolsSpec(Set<String> allowed) {
        StringBuilder sb = new StringBuilder();
        if (allowed.contains("file.list")) sb.append("\n- file.list {\\\"path\\\": string}");
        if (allowed.contains("file.read")) sb.append("\n- file.read {\\\"path\\\": string}");
        if (allowed.contains("file.write")) sb.append("\n- file.write {\\\"path\\\": string, \\\"content\\\": string, \\\"append\\\": boolean}");
        if (allowed.contains("shell.exec")) sb.append("\n- shell.exec {\\\"command\\\": string} (WARN: dangerous commands require explicit confirmation)");
        return sb.toString();
    }

    private static String text(JsonNode n, String field) {
        return n != null && n.has(field) && !n.get(field).isNull() ? n.get(field).asText("") : "";
    }

    private static boolean optBool(JsonNode n, String field) {
        return n != null && n.has(field) && n.get(field).asBoolean(false);
    }

    private static String req(JsonNode n, String field) {
        if (n == null || !n.has(field)) throw new IllegalArgumentException("Missing arg: " + field);
        return n.get(field).asText();
    }

    private static JsonNode safeJson(String json) {
        try {
            JsonNode n = com.example.mas.util.JsonUtils.parseJsonSafe(json);
            if (n == null || !n.has("action")) {
                ObjectMapper m = new ObjectMapper();
                return m.readTree("{\"thought\":\"failed to parse model output\",\"action\":\"no_action\",\"args\":{}} ");
            }
            return n;
        } catch (Exception e) {
            ObjectMapper m = new ObjectMapper();
            try {
                return m.readTree("{\"thought\":\"failed to parse model output\",\"action\":\"no_action\",\"args\":{}} ");
            } catch (Exception ex) {
                return m.createObjectNode();
            }
        }
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...<truncated>";
    }

    private void sendEvent(SseEmitter emitter, java.util.concurrent.atomic.AtomicBoolean closed, String name, String data) {
        if (closed != null && closed.get()) return;
        try {
            emitter.send(SseEmitter.event().name(name).data(data));
        } catch (IllegalStateException ise) {
            if (closed != null) closed.set(true);
            log.info("Agent SSE emitter already completed; drop event {}", name);
        } catch (Exception e) {
            if (closed != null) closed.set(true);
            log.warn("Agent SSE send failed for event {}", name);
            try { emitter.complete(); } catch (Exception ignored) {}
        }
    }
}
