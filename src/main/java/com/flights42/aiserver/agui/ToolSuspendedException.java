package com.flights42.aiserver.agui;

import java.util.List;
import java.util.Map;

import com.agui.community.core.interrupt.Interrupt;

/**
 * Thrown by a tool that needs a decision of the user before it can continue
 * (human in the loop). The run ends with an AG-UI interrupt; the client shows
 * the message with one button per option.
 */
public class ToolSuspendedException extends RuntimeException {

    private final List<SuspendOption> options;

    public ToolSuspendedException(String message, SuspendOption... options) {
        super(message);
        this.options = List.of(options);
    }

    /**
     * The Angular client was written against Mastra's AG-UI adapter and reads
     * the buttons from metadata.mastra.suspendPayload.options.
     */
    Interrupt toInterrupt(String toolCallId) {
        var suspendPayload = Map.of("message", getMessage(), "options", options);
        var metadata = Map.of("mastra", Map.of("suspendPayload", suspendPayload));
        return new Interrupt(toolCallId, "tool_suspend", getMessage(), toolCallId, null, null, metadata);
    }
}
