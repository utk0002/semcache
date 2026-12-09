package com.semcache.gateway;

import java.util.List;
import java.util.function.Consumer;

/** Anything that can answer a chat and stream the answer piece by piece. */
public interface LlmClient {
    void stream(String model, List<Message> messages, Consumer<String> onChunk) throws Exception;
}
