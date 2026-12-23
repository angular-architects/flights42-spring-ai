package com.flights42.aiserver.agui;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import com.agui.community.core.event.Event;
import com.agui.community.core.event.TextMessageContentEvent;
import com.agui.community.core.event.TextMessageEndEvent;
import com.agui.community.core.event.TextMessageStartEvent;
import com.agui.community.core.event.ToolCallArgsEvent;
import com.agui.community.core.event.ToolCallEndEvent;
import com.agui.community.core.event.ToolCallStartEvent;
import com.agui.community.core.message.Role;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.part.StreamingParts;
import org.springframework.ai.chat.messages.part.TextPart;
import org.springframework.ai.chat.messages.part.ToolCallPart;
import org.springframework.ai.chat.model.ChatResponse;

/** Translates the streamed chunks of one model turn into AG-UI events. */
class ModelTurnEvents {

    private final Consumer<Event> events;

    // Groups the tool calls of this turn into one assistant message.
    private final String turnId = UUID.randomUUID().toString();

    private final Set<String> startedToolCalls = new HashSet<>();

    private @Nullable String textMessageId;

    ModelTurnEvents(Consumer<Event> events) {
        this.events = events;
    }

    void onChunk(ChatResponse chunk) {
        if (chunk.getResult() == null) {
            return;
        }
        for (var part : chunk.getResult().getOutput().getParts()) {
            switch (part) {
                case TextPart text when !text.text().isEmpty() -> onText(text.text());
                case ToolCallPart call -> onToolCall(call);
                default -> { } // e.g. reasoning
            }
        }
    }

    void onEnd() {
        if (textMessageId != null) {
            events.accept(new TextMessageEndEvent(textMessageId));
            textMessageId = null;
        }
    }

    private void onText(String delta) {
        if (textMessageId == null) {
            textMessageId = UUID.randomUUID().toString();
            events.accept(new TextMessageStartEvent(textMessageId, Role.ASSISTANT));
        }
        events.accept(new TextMessageContentEvent(textMessageId, delta));
    }

    // The model streams the arguments in partial calls and repeats them in the
    // complete one. So only a call without partial ones sends them at the end.
    private void onToolCall(ToolCallPart part) {
        onEnd();

        var call = part.toolCall();
        var complete = !StreamingParts.isPartial(part);
        var isNew = startedToolCalls.add(call.id());

        if (isNew) {
            events.accept(new ToolCallStartEvent(call.id(), call.name(), turnId, null, null));
        }
        if ((isNew || !complete) && !call.arguments().isEmpty()) {
            events.accept(new ToolCallArgsEvent(call.id(), call.arguments()));
        }
        if (complete) {
            events.accept(new ToolCallEndEvent(call.id()));
        }
    }
}
