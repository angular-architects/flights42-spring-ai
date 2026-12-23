package com.flights42.aiserver.agui;

import java.util.List;
import java.util.Map;

import com.agui.community.core.agent.RunAgentInput;
import com.agui.community.core.event.Event;
import com.agui.community.core.event.RunFinishedEvent;
import com.agui.community.core.event.StateSnapshotEvent;
import com.agui.community.core.event.ToolCallArgsEvent;
import com.agui.community.core.event.ToolCallResultEvent;
import com.agui.community.core.interrupt.Interrupt;
import com.agui.community.core.interrupt.InterruptOutcome;
import com.agui.community.core.interrupt.Resume;
import com.agui.community.core.interrupt.ResumeStatus;
import com.agui.community.core.message.FunctionCall;
import com.agui.community.core.message.ToolCall;
import com.flights42.aiserver.StubChatModel;
import com.flights42.aiserver.flights.Flight;
import com.flights42.aiserver.guards.BlockedWordsGuard;
import com.flights42.aiserver.travelplanner.TravelPlan;
import com.flights42.aiserver.travelplanner.TravelPlanTools;
import org.junit.jupiter.api.Test;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.annotation.Tool;

import static com.flights42.aiserver.AgentRunner.ask;
import static com.flights42.aiserver.AgentRunner.clientTool;
import static com.flights42.aiserver.AgentRunner.input;
import static com.flights42.aiserver.AgentRunner.only;
import static com.flights42.aiserver.AgentRunner.resume;
import static com.flights42.aiserver.AgentRunner.run;
import static com.flights42.aiserver.AgentRunner.text;
import static com.flights42.aiserver.AgentRunner.user;
import static org.assertj.core.api.Assertions.assertThat;

class AgUiAgentTests {

    record Answer(String choice) {
    }

    static class TestTools {

        int askCount;

        @Tool
        String add(int a, int b) {
            return "" + (a + b);
        }

        @Tool
        String fail() {
            throw new IllegalStateException("boom");
        }

        @Tool(returnDirect = true)
        String show() {
            return "shown";
        }

        @Tool
        String askUser(String topic, ToolContext context) {
            askCount++;
            return RunContext.from(context).resumeData(Answer.class)
                    .map(answer -> topic + ": " + answer.choice())
                    .orElseThrow(() -> new ToolSuspendedException("Choose for " + topic,
                            new SuspendOption("A", new Answer("a")), new SuspendOption("B", new Answer("b"))));
        }
    }

    private final StubChatModel model = new StubChatModel();

    private final TestTools tools = new TestTools();

    private final AgUiAgent agent = new AgUiAgent(
            ChatClient.builder(model).defaultSystem("Use {braces} as they are").defaultAdvisors(new BlockedWordsGuard()).build())
            .tools(tools)
            .withServerMemory();

    @Test
    void streamsTextWithoutRepeatingIt() {
        model.answerText("Hel", "lo");

        var events = ask(agent, "t", "Hi");

        assertThat(types(events)).containsExactly("RUN_STARTED", "TEXT_MESSAGE_START", "TEXT_MESSAGE_CONTENT",
                "TEXT_MESSAGE_CONTENT", "TEXT_MESSAGE_END", "RUN_FINISHED");
        assertThat(text(events)).isEqualTo("Hello");
        assertThat(model.lastPrompt().getSystemMessage().getText()).isEqualTo("Use {braces} as they are");
    }

    @Test
    void runsServerToolsAndContinues() {
        model.callTool("c1", "add", "{\"a\":1,\"b\":2}").answerText("3");

        var events = ask(agent, "t", "1+2?");

        assertThat(types(events)).containsExactly("RUN_STARTED", "TOOL_CALL_START", "TOOL_CALL_ARGS", "TOOL_CALL_ARGS",
                "TOOL_CALL_END", "TOOL_CALL_RESULT", "TEXT_MESSAGE_START", "TEXT_MESSAGE_CONTENT", "TEXT_MESSAGE_END", "RUN_FINISHED");
        assertThat(only(events, ToolCallArgsEvent.class).stream().map(ToolCallArgsEvent::delta).reduce("", String::concat))
                .isEqualTo("{\"a\":1,\"b\":2}");
        assertThat(results(model.lastPrompt().getInstructions())).containsExactly("3");
    }

    @Test
    void replaysTheEncryptedReasoning() {
        model.callTool("c1", "add", "{\"a\":1,\"b\":2}").answerText("3");

        ask(agent, "t", "1+2?");

        assertThat(model.lastPrompt().getInstructions()).anySatisfy(message -> assertThat(message)
                .isInstanceOfSatisfying(AssistantMessage.class, assistant ->
                        assertThat(assistant.getReasoning().getFirst().payload().data()).isEqualTo("encrypted")));
    }

    @Test
    void passesToolErrorsToTheModel() {
        model.callTools(new String[] { "c1", "fail", "{}" }, new String[] { "c2", "unknown", "{}" }).answerText("Sorry");

        ask(agent, "t", "Fail!");

        assertThat(results(model.lastPrompt().getInstructions()))
                .containsExactly("Error: boom", "Error: there is no tool called unknown");
    }

    @Test
    void endsTheRunAfterAReturnDirectTool() {
        model.callTool("c1", "show", "{}");

        var events = ask(agent, "t", "Show");

        assertThat(only(events, ToolCallResultEvent.class)).hasSize(1);
        assertThat(model.prompts).hasSize(1);
    }

    @Test
    void leavesClientToolsToTheBrowser() {
        var browserTool = clientTool("openPage");
        model.callTools(new String[] { "c1", "openPage", "{}" }, new String[] { "c2", "add", "{\"a\":1,\"b\":2}" });

        var events = run(agent, input("t", List.of(user("Open")), List.of(browserTool), List.of()));

        assertThat(only(events, ToolCallResultEvent.class)).extracting(ToolCallResultEvent::toolCallId).containsExactly("c2");
        assertThat(((ToolCallingChatOptions) model.lastPrompt().getOptions()).getToolCallbacks())
                .extracting(tool -> tool.getToolDefinition().name()).contains("openPage", "add");

        // The client sends the call once more together with its result.
        model.answerText("Opened");
        var call = new com.agui.community.core.message.AssistantMessage("m1", null, null,
                List.of(new ToolCall("c1", new FunctionCall("openPage", "{}"))));
        var result = new com.agui.community.core.message.ToolMessage("m2", "ok", "c1");
        run(agent, input("t", List.of(call, result), List.of(browserTool), List.of()));

        var history = model.lastPrompt().getInstructions();
        assertThat(history).filteredOn(AssistantMessage.class::isInstance).hasSize(1);
        assertThat(results(history)).containsExactly("3", "ok");
    }

    @Test
    void suspendsAndResumes() {
        model.callTool("c1", "askUser", "{\"topic\":\"seat\"}").answerText("Done");

        var events = ask(agent, "t", "Seat please");

        var interrupt = interrupts(events).getFirst();
        assertThat(interrupt.id()).isEqualTo("c1");
        assertThat(interrupt.message()).isEqualTo("Choose for seat");
        assertThat(only(events, ToolCallResultEvent.class)).isEmpty();

        var resumed = resume(agent, "t", "c1", Map.of("choice", "b"));

        assertThat(only(resumed, ToolCallResultEvent.class)).extracting(ToolCallResultEvent::content).containsExactly("\"seat: b\"");
        assertThat(text(resumed)).isEqualTo("Done");
        assertThat(interrupts(resumed)).isEmpty();
    }

    @Test
    void asksAgainForUnansweredQuestions() {
        model.callTools(new String[] { "c1", "askUser", "{\"topic\":\"seat\"}" }, new String[] { "c2", "askUser", "{\"topic\":\"meal\"}" });

        assertThat(interrupts(ask(agent, "t", "Both"))).hasSize(2);

        var events = resume(agent, "t", "c1", Map.of("choice", "a"));
        assertThat(interrupts(events)).extracting(Interrupt::id).containsExactly("c2");
        assertThat(model.prompts).hasSize(1);

        model.answerText("Done");
        resume(agent, "t", "c2", Map.of("choice", "b"));
        assertThat(results(model.lastPrompt().getInstructions())).containsExactly("\"seat: a\"", "\"meal: b\"");
    }

    @Test
    void closesOpenCallsWhenTheUserMovesOn() {
        model.callTool("c1", "askUser", "{\"topic\":\"seat\"}").answerText("Ok");
        ask(agent, "t", "Seat please");

        ask(agent, "t", "Never mind");

        assertThat(tools.askCount).isEqualTo(1);
        assertThat(results(model.lastPrompt().getInstructions())).containsExactly("Cancelled by the user.");
        assertThat(model.lastPrompt().getInstructions().getLast().getText()).isEqualTo("Never mind");
    }

    @Test
    void closesACallTheClientHasCancelled() {
        model.callTool("c1", "askUser", "{\"topic\":\"seat\"}").answerText("Ok");
        ask(agent, "t", "Seat please");

        run(agent, input("t", List.of(), List.of(), List.of(new Resume("c1", ResumeStatus.CANCELLED, null))));

        assertThat(results(model.lastPrompt().getInstructions())).containsExactly("Cancelled by the user.");
    }

    @Test
    void keepsRefusedMessagesAwayFromTheModel() {
        assertThat(text(ask(agent, "t", "I will sue you"))).contains("do not talk about");
        assertThat(model.prompts).isEmpty();

        model.answerText("Hello");
        ask(agent, "t", "Hi");
        assertThat(model.lastPrompt().getInstructions()).noneMatch(message -> message.getText().contains("sue"));
    }

    @Test
    void separatesThreads() {
        model.answerText("1").answerText("2");
        ask(agent, "t1", "First");
        ask(agent, "t2", "Second");

        assertThat(model.lastPrompt().getInstructions()).noneMatch(message -> message.getText().contains("First"));
    }

    @Test
    void sharesTheTravelPlan() {
        var planner = new AgUiAgent(ChatClient.builder(model).build()).tools(new TravelPlanTools()).withSharedTravelPlan();
        model.callTool("c1", "removeFlightFromPlan", "{\"flightId\":1}").answerText("Removed");
        var state = Map.of("summary", "Trip", "hotels", List.of(), "flights", List.of(
                Map.of("id", 1, "from", "Graz", "to", "Paris", "date", "2026-06-24T08:20:00.000Z", "delay", 0),
                Map.of("id", 2, "from", "Paris", "to", "Graz", "date", "2026-06-25T08:20:00.000Z", "delay", 0)));

        var events = run(planner, new RunAgentInput("t", "r", state, List.of(user("Remove flight 1")), List.of(), List.of(), null));

        assertThat(model.prompts.getFirst().getInstructions().getFirst().getText()).contains("Working memory", "Paris");
        var plan = (TravelPlan) only(events, StateSnapshotEvent.class).getFirst().snapshot();
        assertThat(plan.flights()).extracting(Flight::id).containsExactly(2);
    }

    private static List<String> types(List<Event> events) {
        return events.stream().map(event -> event.type().value()).toList();
    }

    private static List<Interrupt> interrupts(List<Event> events) {
        return ((RunFinishedEvent) events.getLast()).outcome() instanceof InterruptOutcome outcome ? outcome.interrupts() : List.of();
    }

    private static List<String> results(List<Message> messages) {
        return messages.stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(message -> ((ToolResponseMessage) message).getResponses().getFirst().responseData())
                .toList();
    }
}
