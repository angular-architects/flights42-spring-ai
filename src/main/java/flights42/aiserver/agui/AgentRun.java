package flights42.aiserver.agui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.agui.community.core.agent.RunAgentInput;
import com.agui.community.core.event.Event;
import com.agui.community.core.event.RunFinishedEvent;
import com.agui.community.core.event.RunStartedEvent;
import com.agui.community.core.event.StateSnapshotEvent;
import com.agui.community.core.event.ToolCallResultEvent;
import com.agui.community.core.interrupt.Interrupt;
import com.agui.community.core.interrupt.InterruptOutcome;
import com.agui.community.core.interrupt.Resume;
import com.agui.community.core.interrupt.ResumeStatus;
import com.agui.community.core.message.Role;
import flights42.aiserver.a2ui.A2uiUserActions;
import flights42.aiserver.travelplanner.TravelPlan;
import tools.jackson.databind.json.JsonMapper;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.GuardrailRefusal;
import org.springframework.ai.chat.model.MessageAggregator;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.execution.ToolExecutionException;

/**
 * One run of an agent: calls the model, runs the tools it asks for, calls the
 * model again with their results and so on. Everything is reported to the client
 * as AG-UI events.
 *
 * Spring AI could run this loop on its own. We need our own one as the client
 * wants to see the tool results, brings its own tools and answers interrupts.
 */
class AgentRun {

    private static final int MAX_TURNS = 20;

    private final AgUiAgent agent;

    private final RunAgentInput input;

    private final Consumer<Event> events;

    private final RunContext context;

    private final List<Message> history = new ArrayList<>();

    private final Map<String, ToolCallback> serverTools;

    AgentRun(AgUiAgent agent, RunAgentInput input, Consumer<Event> events) {
        this.agent = agent;
        this.input = input;
        this.events = events;
        this.context = new RunContext(events);
        this.serverTools = new LinkedHashMap<>(agent.tools);
    }

    void execute() {
        events.accept(new RunStartedEvent(input.threadId(), input.runId()));

        if (agent.mcpApps != null) {
            var answer = agent.mcpApps.answerRequestOfApp(input.forwardedProps());
            if (answer.isPresent()) {
                events.accept(new RunFinishedEvent(input.threadId(), input.runId(), null, answer.get(), null, null));
                return; // not a message to the agent: neither the model nor the history is involved
            }
            agent.mcpApps.tools().forEach(tool -> serverTools.put(tool.getToolDefinition().name(), tool));
        }

        if (agent.sharedTravelPlan) {
            context.setPlan(TravelPlan.fromState(input.state()));
        }

        var interrupts = converse();

        if (agent.sharedTravelPlan) {
            events.accept(new StateSnapshotEvent(context.plan()));
        }

        var outcome = interrupts.isEmpty() ? null : new InterruptOutcome(interrupts);
        events.accept(new RunFinishedEvent(input.threadId(), input.runId(), outcome, null, null, null));
    }

    /** Returns the open questions to the user, usually none. */
    private List<Interrupt> converse() {
        var interrupts = prepareHistory();
        if (!interrupts.isEmpty()) {
            return interrupts;
        }

        for (var turn = 0; turn < MAX_TURNS; turn++) {
            var response = callModel();
            if (GuardrailRefusal.isRefusal(response)) {
                return List.of(); // not saved: otherwise the model would see the refused message next time
            }

            var answer = response.getResult().getOutput();
            history.add(answer);
            save();

            var serverCalls = answer.getToolCalls().stream().filter(call -> !isClientTool(call)).toList();
            interrupts = runTools(serverCalls, Map.of());

            var hasClientCalls = serverCalls.size() < answer.getToolCalls().size();
            if (serverCalls.isEmpty() || hasClientCalls || !interrupts.isEmpty() || serverCalls.stream().anyMatch(this::isReturnDirect)) {
                return interrupts;
            }
        }
        throw new IllegalStateException("The agent did not finish within " + MAX_TURNS + " turns.");
    }

    // ---- History -------------------------------------------------------------------

    private List<Interrupt> prepareHistory() {
        var messages = AgUiMessages.toSpringAi(input.messages());

        if (agent.conversations == null) {
            history.addAll(messages); // the client sends the whole conversation
        }
        else {
            history.addAll(agent.conversations.load(input.threadId()));

            // Results of client tools
            messages.stream()
                    .filter(message -> message instanceof ToolResponseMessage result && isOpen(result))
                    .forEach(history::add);

            var interrupts = resumeToolCalls();
            if (!interrupts.isEmpty()) {
                return interrupts;
            }

            // The user wrote a new message instead of answering. The model API
            // rejects a history with unanswered calls.
            openToolCalls().forEach(call -> addToolResult(call, "Cancelled by the user."));

            messages.stream().filter(UserMessage.class::isInstance).forEach(history::add);
        }

        if (agent.a2uiUserActions) {
            A2uiUserActions.toUserMessage(input.forwardedProps()).ifPresent(history::add);
        }
        return List.of();
    }

    /** Runs the suspended tools again, this time with the user's answers. */
    private List<Interrupt> resumeToolCalls() {
        if (input.resume().isEmpty()) {
            return List.of();
        }

        var answers = input.resume().stream().collect(Collectors.toMap(Resume::interruptId, answer -> answer));
        var calls = openToolCalls().stream()
                .filter(call -> !isClientTool(call))
                .filter(call -> !isCancelled(answers.get(call.id())))
                .toList();

        // A call the user has not answered yet simply suspends once more.
        return runTools(calls, answers);
    }

    private static boolean isCancelled(@Nullable Resume answer) {
        return answer != null && answer.status() == ResumeStatus.CANCELLED;
    }

    private List<ToolCall> openToolCalls() {
        var answered = history.stream()
                .filter(ToolResponseMessage.class::isInstance)
                .flatMap(message -> ((ToolResponseMessage) message).getResponses().stream())
                .map(ToolResponseMessage.ToolResponse::id)
                .collect(Collectors.toSet());

        return history.stream()
                .filter(AssistantMessage.class::isInstance)
                .flatMap(message -> ((AssistantMessage) message).getToolCalls().stream())
                .filter(call -> !answered.contains(call.id()))
                .toList();
    }

    private boolean isOpen(ToolResponseMessage result) {
        var id = result.getResponses().getFirst().id();
        return openToolCalls().stream().anyMatch(call -> call.id().equals(id));
    }

    private void save() {
        if (agent.conversations != null) {
            agent.conversations.save(input.threadId(), history);
        }
    }

    // ---- Model ---------------------------------------------------------------------

    private ChatResponse callModel() {
        var turnEvents = new ModelTurnEvents(events);
        var response = new AtomicReference<ChatResponse>();

        var chunks = agent.chatClient.prompt()
                .messages(messagesForModel())
                .toolCallbacks(allTools())
                .advisors(AdvisorParams.toolCallingAdvisorAutoRegister(false))
                .stream()
                .chatResponse()
                .doOnNext(turnEvents::onChunk);

        // Puts the chunks together. The result also carries the encrypted
        // reasoning the model needs to see again in the next turn.
        new MessageAggregator().aggregate(chunks, response::set).blockLast();

        turnEvents.onEnd();
        return response.get();
    }

    private List<Message> messagesForModel() {
        if (!agent.sharedTravelPlan) {
            return history;
        }
        var plan = new SystemMessage("""
                ## Working memory (current travel plan)

                %s""".formatted(JsonMapper.shared().writeValueAsString(context.plan())));
        return Stream.concat(Stream.of(plan), history.stream()).toList();
    }

    private List<ToolCallback> allTools() {
        var tools = new ArrayList<>(serverTools.values());
        input.tools().stream().map(ClientTool::of).forEach(tools::add);
        return tools;
    }

    // ---- Tools ---------------------------------------------------------------------

    private List<Interrupt> runTools(List<ToolCall> calls, Map<String, Resume> answers) {
        var interrupts = new ArrayList<Interrupt>();
        for (var call : calls) {
            var answer = answers.get(call.id());
            try {
                var result = runTool(call, answer == null ? null : answer.payload());
                addToolResult(call, result);
                events.accept(new ToolCallResultEvent(UUID.randomUUID().toString(), call.id(), result, Role.TOOL, null, null));
            }
            catch (ToolSuspendedException e) {
                interrupts.add(e.toInterrupt(call.id())); // the call stays open in the history
            }
        }
        save();
        return interrupts;
    }

    private String runTool(ToolCall call, @Nullable Object resumeData) {
        var tool = serverTools.get(call.name());
        if (tool == null) {
            return "Error: there is no tool called " + call.name();
        }
        try {
            var arguments = call.arguments().isBlank() ? "{}" : call.arguments();
            return tool.call(arguments, context.forToolCall(call.id(), resumeData));
        }
        catch (ToolExecutionException e) {
            if (e.getCause() instanceof ToolSuspendedException suspended) {
                throw suspended;
            }
            return "Error: " + e.getMessage(); // lets the model correct its call
        }
    }

    private void addToolResult(ToolCall call, String result) {
        history.add(AgUiMessages.toolResult(call.id(), call.name(), result));
    }

    private boolean isClientTool(ToolCall call) {
        return input.tools().stream().anyMatch(tool -> tool.name().equals(call.name()));
    }

    private boolean isReturnDirect(ToolCall call) {
        var tool = serverTools.get(call.name());
        return tool != null && tool.getToolMetadata().returnDirect();
    }
}
