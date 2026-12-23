package com.flights42.aiserver;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

import reactor.core.publisher.Flux;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.part.MessagePart;
import org.springframework.ai.chat.messages.part.OpaquePayload;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.ai.chat.messages.part.StreamingParts;
import org.springframework.ai.chat.messages.part.TextPart;
import org.springframework.ai.chat.messages.part.ToolCallPart;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;

/** Plays back prepared answers in the same chunks as the OpenAI Responses API and records the prompts. */
public class StubChatModel implements ChatModel {

    public final List<Prompt> prompts = new ArrayList<>();

    private final Queue<List<MessagePart>> turns = new ArrayDeque<>();

    private int responseId;

    public StubChatModel answerText(String... deltas) {
        var parts = new ArrayList<MessagePart>();
        for (var delta : deltas) {
            parts.add(StreamingParts.partial(TextPart.of(delta), 0));
        }
        turns.add(parts);
        return this;
    }

    /** Every tool call is given as id, name, arguments. */
    public StubChatModel callTools(String[]... calls) {
        var parts = new ArrayList<MessagePart>();
        var reasoning = new ReasoningPart(null, null, new OpaquePayload("openai", "encrypted_content", "encrypted"), Map.of());
        parts.add(StreamingParts.partial(reasoning, 0));
        for (var i = 0; i < calls.length; i++) {
            var call = calls[i];
            var half = call[2].length() / 2;
            parts.add(StreamingParts.partial(toolCall(call, ""), i + 1));
            parts.add(StreamingParts.partial(toolCall(call, call[2].substring(0, half)), i + 1));
            parts.add(StreamingParts.partial(toolCall(call, call[2].substring(half)), i + 1));
            parts.add(StreamingParts.complete(toolCall(call, call[2]), i + 1));
        }
        turns.add(parts);
        return this;
    }

    public StubChatModel callTool(String id, String name, String arguments) {
        return callTools(new String[] { id, name, arguments });
    }

    public Prompt lastPrompt() {
        return prompts.getLast();
    }

    public void reset() {
        prompts.clear();
        turns.clear();
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        prompts.add(prompt);
        var parts = turns.remove();
        var metadata = ChatResponseMetadata.builder().id("resp-" + responseId++).build();
        return Flux.fromIterable(parts)
                .map(part -> new ChatResponse(
                        List.of(new Generation(AssistantMessage.builder().part(part).build())), metadata));
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        var text = new StringBuilder();
        turns.remove().forEach(part -> text.append(((TextPart) part).text()));
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text.toString()))));
    }

    @Override
    public ChatOptions getOptions() {
        return OpenAiResponsesChatOptions.builder().build();
    }

    private static ToolCallPart toolCall(String[] call, String arguments) {
        return ToolCallPart.of(new ToolCall(call[0], "function", call[1], arguments));
    }
}
