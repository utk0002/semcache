package com.semcache.gateway;

import java.util.List;
import java.util.function.Consumer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Fake LLM so the project runs with no API key. Slow on purpose, like a real one. */
@Component
@ConditionalOnProperty(name = "semcache.llm.mode", havingValue = "mock", matchIfMissing = true)
public class MockLlmClient implements LlmClient {

    @Override
    public void stream(String model, List<Message> messages, Consumer<String> onChunk) throws Exception {
        String prompt = messages.get(messages.size() - 1).content();
        String answer = "This is a mock answer to: \"" + prompt + "\". "
                + "Set LLM_MODE=openai to use a real model.";
        for (String word : answer.split("(?<=\\s)")) {
            onChunk.accept(word);
            Thread.sleep(80);
        }
    }
}
