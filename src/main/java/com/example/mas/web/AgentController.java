package com.example.mas.web;

import com.example.mas.agent.AgentOrchestrator;
import com.example.mas.agent.ConfirmationHub;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private static final Logger log = LoggerFactory.getLogger(AgentController.class);

    private final AgentOrchestrator agent;
    private final ConfirmationHub confirmations;

    public AgentController(AgentOrchestrator agent, ConfirmationHub confirmations) {
        this.agent = agent;
        this.confirmations = confirmations;
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter run(@RequestParam("task") String task,
                          @RequestParam(value = "sessionId", required = false) String sessionId,
                          @RequestParam(value = "tools", required = false) String tools,
                          @RequestParam(value = "temperature", required = false) Double temperature,
                          @RequestParam(value = "systemPrompt", required = false) String systemPrompt,
                          @RequestParam(value = "autoConfirm", required = false, defaultValue = "false") boolean autoConfirm) {
        SseEmitter emitter = new SseEmitter(3_600_000L);
        var allowed = parseTools(tools);
        var options = new AgentOrchestrator.Options(allowed, temperature, systemPrompt, autoConfirm);
        new Thread(() -> agent.run(task, sessionId, emitter, options), "agent-thread").start();
        return emitter;
    }

    @GetMapping(path = "/confirm")
    public String confirm(@RequestParam("token") String token, @RequestParam("allow") boolean allow) {
        confirmations.resolve(token, allow);
        return allow ? "OK: allowed" : "OK: rejected";
    }

    private static java.util.Set<String> parseTools(String s) {
        if (s == null || s.isBlank()) return java.util.Set.of();
        String[] parts = s.split(",");
        java.util.Set<String> set = new java.util.HashSet<>();
        for (String p : parts) {
            p = p.trim().toLowerCase();
            if (p.equals("file")) { set.add("file.list"); set.add("file.read"); set.add("file.write"); }
            if (p.equals("shell") || p.equals("cmd")) { set.add("shell.exec"); }
            // allow direct action names too
            if (p.startsWith("file.")) set.add(p);
            if (p.equals("shell.exec")) set.add(p);
        }
        return set;
    }
}
