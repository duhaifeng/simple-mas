package com.example.mas.web;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.StreamingResponseHandler;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;
import com.example.mas.config.OllamaProperties;
import com.example.mas.config.ModelBehaviorProperties;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.example.mas.service.ChatSessionMemoryStore;
import com.example.mas.util.ModelPromptUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final StreamingChatLanguageModel streamingModel;
    private final ChatSessionMemoryStore memoryStore;
    private final OllamaProperties props;
    private final ModelBehaviorProperties behavior;

    public ChatController(StreamingChatLanguageModel streamingModel, ChatSessionMemoryStore memoryStore, OllamaProperties props, ModelBehaviorProperties behavior) {
        this.streamingModel = streamingModel;
        this.memoryStore = memoryStore;
        this.props = props;
        this.behavior = behavior;
    }

    @GetMapping
    public ResponseEntity<String> chat(@RequestParam("prompt") String prompt) throws InterruptedException {
        StringBuilder full = new StringBuilder();
        CountDownLatch done = new CountDownLatch(1);

        log.info("Streaming start: {}", prompt);

        List<ChatMessage> msgs = new ArrayList<>();
        if (ModelPromptUtil.isQwenModel(props.getModel())) {
            String base = behavior.getSystemPromptPrefix() + behavior.getAssistantSystem();
            String sys = ModelPromptUtil.addNoThinkToSystem(base, props.getModel(), behavior.isQwenNoThinkEnabled(), behavior.getQwenNoThinkToken());
            msgs.add(SystemMessage.from(sys));
        }
        msgs.add(UserMessage.from(prompt));

        streamingModel.generate(msgs, new StreamingResponseHandler<AiMessage>() {
            @Override
            public void onNext(String token) {
                // Print streaming tokens as logs
                log.info("{}", token);
                full.append(token);
            }

            @Override
            public void onComplete(Response<AiMessage> response) {
                log.info("Streaming complete.");
                done.countDown();
            }

            @Override
            public void onError(Throwable error) {
                log.error("Streaming error", error);
                done.countDown();
            }
        });

        done.await();
        return ResponseEntity.ok(full.toString());
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@RequestParam("prompt") String prompt,
                                 @RequestParam(value = "sessionId") String sessionId,
                                 @RequestParam(value = "reset", required = false, defaultValue = "false") boolean reset) {
        SseEmitter emitter = new SseEmitter(3_600_000L); // 1h timeout
        final java.util.concurrent.atomic.AtomicBoolean closed = new java.util.concurrent.atomic.AtomicBoolean(false);

        if (sessionId == null || sessionId.isBlank()) {
            try {
                emitter.send(SseEmitter.event().name("error").data("sessionId is required"));
            } catch (Exception ignored) {}
            emitter.complete();
            return emitter;
        }

        if (reset) {
            memoryStore.clear(sessionId);
        }

        MessageWindowChatMemory memory = memoryStore.get(sessionId);

        log.info("SSE streaming start. sessionId={}, prompt={}", sessionId, prompt);

        // add user message to memory and construct messages
        memory.add(UserMessage.from(prompt));
        List<ChatMessage> messages = new ArrayList<>(memory.messages());
        if (ModelPromptUtil.isQwenModel(props.getModel())) {
            String base = behavior.getSystemPromptPrefix() + behavior.getAssistantSystem();
            String sys = ModelPromptUtil.addNoThinkToSystem(base, props.getModel(), behavior.isQwenNoThinkEnabled(), behavior.getQwenNoThinkToken());
            messages.add(0, SystemMessage.from(sys));
        }

        streamingModel.generate(messages, new StreamingResponseHandler<AiMessage>() {
            @Override
            public void onNext(String token) {
                if (closed.get()) return;
                try {
                    // stream token to client and log
                    emitter.send(SseEmitter.event().name("token").data(token));
                    log.info("{}", token);
                } catch (IllegalStateException ise) {
                    // emitter already completed/closed
                    closed.set(true);
                    log.info("SSE emitter already completed; stop sending tokens");
                } catch (Exception e) {
                    closed.set(true);
                    log.warn("Client disconnected or send failed");
                    try { emitter.complete(); } catch (Exception ignored) {}
                }
            }

            @Override
            public void onComplete(Response<AiMessage> response) {
                // persist AI message to memory
                AiMessage ai = response.content();
                if (ai != null) {
                    memory.add(ai);
                }
                if (!closed.get()) {
                    try { emitter.send(SseEmitter.event().name("done").data("[DONE]")); } catch (Exception ignored) { }
                    try { emitter.complete(); } catch (Exception ignored) {}
                }
                closed.set(true);
                log.info("SSE streaming complete.");
            }

            @Override
            public void onError(Throwable error) {
                if (!closed.get()) {
                    try { emitter.send(SseEmitter.event().name("error").data(error.getMessage())); } catch (Exception ignored) { }
                    try { emitter.completeWithError(error); } catch (Exception ignored) {}
                }
                closed.set(true);
                log.error("SSE streaming error", error);
            }
        });

        emitter.onTimeout(() -> {
            if (!closed.getAndSet(true)) {
                log.warn("SSE emitter timeout");
                try { emitter.complete(); } catch (Exception ignored) {}
            }
        });
        emitter.onCompletion(() -> {
            closed.set(true);
            log.info("SSE emitter completed");
        });

        return emitter;
    }

    @PostMapping("/clear")
    public ResponseEntity<Void> clear(@RequestParam("sessionId") String sessionId) {
        memoryStore.clear(sessionId);
        return ResponseEntity.ok().build();
    }
}
