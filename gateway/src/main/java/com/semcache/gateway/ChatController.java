package com.semcache.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final EmbeddingClient embeddings;
    private final CacheStore cache;
    private final LlmClient llm;
    private final Stats stats;
    private final ObjectMapper mapper;
    private final ExecutorService executor = Executors.newCachedThreadPool();

    public ChatController(EmbeddingClient embeddings, CacheStore cache, LlmClient llm,
                          Stats stats, ObjectMapper mapper) {
        this.embeddings = embeddings;
        this.cache = cache;
        this.llm = llm;
        this.stats = stats;
        this.mapper = mapper;
    }

    /**
     * DEMO NOTE: the user id comes from the X-User-Id header. In a real system, take it from
     * a verified login token (JWT / API key), never from something the client can freely choose.
     */
    @PostMapping(value = "/v1/chat/completions", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chat(@RequestBody ChatRequest req,
                           @RequestHeader(value = "X-User-Id", defaultValue = "anon") String userId,
                           HttpServletResponse response) throws Exception {

        String prompt = req.lastUserMessage();
        String model = req.model() == null ? "default" : req.model();
        float[] vector = embeddings.embed(prompt);

        Optional<String> cached = cache.lookup(userId, model, vector);
        SseEmitter emitter = new SseEmitter(120_000L);

        if (cached.isPresent()) {
            stats.hit();
            response.setHeader("X-Cache", "HIT");
            executor.submit(() -> replay(emitter, cached.get()));
        } else {
            stats.miss();
            response.setHeader("X-Cache", "MISS");
            executor.submit(() -> forward(emitter, userId, model, prompt, req, vector));
        }
        return emitter;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return stats.snapshot();
    }

    @PostMapping("/stats/reset")
    public Map<String, Object> reset() {
        stats.reset();
        return stats.snapshot();
    }

    /** HIT: send the saved answer word by word, so clients see the same kind of stream. */
    private void replay(SseEmitter emitter, String answer) {
        try {
            for (String piece : answer.split("(?<=\\s)")) {
                sendChunk(emitter, piece);
                Thread.sleep(15);
            }
            emitter.send(SseEmitter.event().data("[DONE]"));
            emitter.complete();
        } catch (Exception e) {
            emitter.completeWithError(e);
        }
    }

    /** MISS: stream from the LLM to the client AND collect the full text to save it. */
    private void forward(SseEmitter emitter, String userId, String model, String prompt,
                         ChatRequest req, float[] vector) {
        StringBuilder full = new StringBuilder();
        try {
            llm.stream(model, req.messages(), chunk -> {
                try {
                    sendChunk(emitter, chunk);
                    full.append(chunk);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });
            cache.store(userId, model, prompt, full.toString(), vector); // only after a complete answer
            emitter.send(SseEmitter.event().data("[DONE]"));
            emitter.complete();
        } catch (Exception e) {
            log.error("Upstream call failed", e);
            emitter.completeWithError(e);
        }
    }

    private void sendChunk(SseEmitter emitter, String piece) throws IOException {
        emitter.send(SseEmitter.event().data(mapper.writeValueAsString(Map.of("content", piece))));
    }
}
