package com.semcache.gateway;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/** Same shape as the OpenAI chat request, so existing clients work unchanged. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChatRequest(String model, List<Message> messages) {

    public String lastUserMessage() {
        if (messages == null || messages.isEmpty()) {
            throw new IllegalArgumentException("messages must not be empty");
        }
        for (int i = messages.size() - 1; i >= 0; i--) {
            if ("user".equals(messages.get(i).role())) {
                return messages.get(i).content();
            }
        }
        return messages.get(messages.size() - 1).content();
    }
}
