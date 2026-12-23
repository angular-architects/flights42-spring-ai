package com.flights42.aiserver.agui;

import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import com.agui.community.core.event.Event;
import com.flights42.aiserver.travelplanner.TravelPlan;
import tools.jackson.databind.json.JsonMapper;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * Everything that belongs to one request. The tools are singletons, so they
 * get it as a parameter: Spring AI passes the ToolContext on to them.
 */
public class RunContext {

    private static final String KEY = "runContext";

    private static final JsonMapper JSON = JsonMapper.shared();

    private final Consumer<Event> events;

    private TravelPlan plan = TravelPlan.EMPTY;

    private String toolCallId = "";

    private @Nullable Object resumeData;

    public RunContext(Consumer<Event> events) {
        this.events = events;
    }

    public static RunContext from(ToolContext toolContext) {
        return (RunContext) toolContext.getContext().get(KEY);
    }

    /** Sends an AG-UI event to the client while the tool is still running. */
    public void send(Event event) {
        events.accept(event);
    }

    /** The travel plan of this request (AG-UI shared state). */
    public TravelPlan plan() {
        return plan;
    }

    public void setPlan(TravelPlan plan) {
        this.plan = plan;
    }

    /** The id of the tool call that is currently running. */
    public String toolCallId() {
        return toolCallId;
    }

    /** The user's answer if a suspended tool call is resumed, otherwise empty. */
    public <T> Optional<T> resumeData(Class<T> type) {
        return Optional.ofNullable(resumeData).map(data -> JSON.convertValue(data, type));
    }

    ToolContext forToolCall(String toolCallId, @Nullable Object resumeData) {
        this.toolCallId = toolCallId;
        this.resumeData = resumeData;
        return new ToolContext(Map.of(KEY, this));
    }
}
