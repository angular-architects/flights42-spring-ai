package com.flights42.aiserver.guards;

import java.util.List;
import java.util.regex.Pattern;

import reactor.core.publisher.Flux;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.GuardrailRefusal;
import org.springframework.core.Ordered;

/**
 * The simplest kind of guardrail: a fixed rule without a model call. A word list
 * is easy to bypass; this example mainly shows how a guardrail is built.
 */
public class BlockedWordsGuard implements StreamAdvisor {

    static final String REFUSAL = "This request contains a term we do not talk about here.";

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        // After a tool call, the last message is a tool result: nothing new from the user.
        if (request.prompt().getLastUserOrToolResponseMessage() instanceof UserMessage message
                && containsBlockedWord(message.getText())) {
            var refusal = new ChatResponse(List.of(GuardrailRefusal.generation(REFUSAL)));
            return Flux.just(ChatClientResponse.builder().chatResponse(refusal).context(request.context()).build());
        }
        return chain.nextStream(request);
    }

    static boolean containsBlockedWord(String text) {
        // \b matches whole words only, so "sue" does not block "issue".
        return loadBlockedWords().stream()
                .map(word -> Pattern.compile("\\b" + Pattern.quote(word) + "\\b", Pattern.CASE_INSENSITIVE))
                .anyMatch(pattern -> pattern.matcher(text).find());
    }

    /** Simulates loading the list from a database or config service. */
    private static List<String> loadBlockedWords() {
        try {
            Thread.sleep(300);
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return List.of("competitor", "lawsuit", "sue");
    }

    @Override
    public String getName() {
        return "Blocked Words Guard";
    }

    /** Before the DecisionGuardrailAdvisor: the cheap check comes first. */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 50;
    }
}
