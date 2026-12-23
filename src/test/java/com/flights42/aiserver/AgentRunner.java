package com.flights42.aiserver;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.agui.community.core.agent.Agent;
import com.agui.community.core.agent.RunAgentInput;
import com.agui.community.core.event.Event;
import com.agui.community.core.event.TextMessageContentEvent;
import com.agui.community.core.interrupt.Resume;
import com.agui.community.core.interrupt.ResumeStatus;
import com.agui.community.core.message.Message;
import com.agui.community.core.message.UserMessage;
import com.agui.community.core.tool.Tool;
import com.agui.community.core.tool.ToolParameters;
import reactor.adapter.JdkFlowAdapter;

/** Runs an agent without HTTP and collects its events. */
public final class AgentRunner {

    private AgentRunner() {
    }

    public static List<Event> ask(Agent agent, String threadId, String question) {
        return run(agent, input(threadId, List.of(user(question)), List.of(), List.of()));
    }

    public static List<Event> resume(Agent agent, String threadId, String interruptId, Map<String, Object> payload) {
        return run(agent, input(threadId, List.of(), List.of(), List.of(new Resume(interruptId, ResumeStatus.RESOLVED, payload))));
    }

    public static List<Event> run(Agent agent, RunAgentInput input) {
        return JdkFlowAdapter.flowPublisherToFlux(agent.run(input)).collectList().block();
    }

    public static RunAgentInput input(String threadId, List<Message> messages, List<Tool> tools, List<Resume> resume) {
        return new RunAgentInput(threadId, UUID.randomUUID().toString(), null, messages, tools, List.of(), null, resume);
    }

    public static UserMessage user(String text) {
        return new UserMessage(UUID.randomUUID().toString(), text);
    }

    public static Tool clientTool(String name) {
        return new Tool(name, "Runs in the browser", new ToolParameters(Map.of(), List.of()));
    }

    public static <T extends Event> List<T> only(List<Event> events, Class<T> type) {
        return events.stream().filter(type::isInstance).map(type::cast).toList();
    }

    public static String text(List<Event> events) {
        return String.join("", only(events, TextMessageContentEvent.class).stream().map(TextMessageContentEvent::delta).toList());
    }
}
