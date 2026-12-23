package com.flights42.aiserver.a2ui;

import java.util.Map;
import java.util.Optional;

import tools.jackson.databind.json.JsonMapper;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.UserMessage;

public final class A2uiUserActions {

    private A2uiUserActions() {
    }

    /**
     * The A2UI renderer reports a button click as forwardedProps.a2uiAction.userAction.
     * Like AG-UI's A2UI middleware, we hand it to the model as an additional user message.
     */
    public static Optional<UserMessage> toUserMessage(@Nullable Object forwardedProps) {
        if (forwardedProps instanceof Map<?, ?> props
                && props.get("a2uiAction") instanceof Map<?, ?> action
                && action.get("userAction") instanceof Map<?, ?> userAction) {
            return Optional.of(new UserMessage("A2UI user action:\n" + JsonMapper.shared().writeValueAsString(userAction)));
        }
        return Optional.empty();
    }
}
