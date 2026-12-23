package com.flights42.aiserver.agui;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.ai.chat.messages.Message;

/**
 * The conversations of one agent, keyed by AG-UI thread id. In memory only,
 * so a restart of the server clears them. There is no login in this demo.
 */
class ConversationStore {

    private final Map<String, List<Message>> conversations = new ConcurrentHashMap<>();

    List<Message> load(String threadId) {
        return conversations.getOrDefault(threadId, List.of());
    }

    void save(String threadId, List<Message> messages) {
        conversations.put(threadId, List.copyOf(messages));
    }
}
