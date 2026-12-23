package com.flights42.aiserver.evals;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import com.agui.community.core.event.Event;
import com.agui.community.core.event.ToolCallArgsEvent;
import com.agui.community.core.event.ToolCallStartEvent;
import com.flights42.aiserver.AgentRunner;
import com.flights42.aiserver.agui.AgUiAgent;
import com.flights42.aiserver.evals.AnswerJudge.Grade;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static com.flights42.aiserver.AgentRunner.only;
import static org.assertj.core.api.Assertions.assertThat;

/** Evals call the real model, so they need OPENAI_API_KEY and are slower than unit tests. */
@Tag("eval")
@SpringBootTest
class TicketingAgentEvals {

    @Autowired
    AgUiAgent ticketingAgent;

    @Autowired
    ChatClient.Builder chatClientBuilder;

    @Test
    void cancelMyFlightToFrance() {
        var events = ask("Cancel my flight to France");

        // Cancelling waits for the user's approval, so nothing is cancelled here.
        var callId = only(events, ToolCallStartEvent.class).stream()
                .filter(call -> call.toolCallName().equals("cancelFlightTool"))
                .findFirst().orElseThrow().toolCallId();
        var arguments = String.join("", only(events, ToolCallArgsEvent.class).stream()
                .filter(args -> args.toolCallId().equals(callId))
                .map(ToolCallArgsEvent::delta).toList());
        assertThat(arguments).contains("516");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Did I book France?       | Yes, the flight from Graz to Paris is booked
            Show my flight to France | Shows the booked flight from Graz to Paris and no other
            """)
    void answersQuestionsAboutBookedFlights(String question, String expectedAnswer) {
        // Models are not deterministic, so we ask five times.
        var answers = IntStream.range(0, 5).parallel().mapToObj(_ -> ask(question)).toList();

        // Every answer must be based on the booked flights ...
        assertThat(answers).allSatisfy(events -> assertThat(only(events, ToolCallStartEvent.class))
                .extracting(ToolCallStartEvent::toolCallName).contains("findBookedFlightsTool"));

        // ... and at least 80 % of the answers must be right.
        var judge = new AnswerJudge(chatClientBuilder);
        var grades = answers.parallelStream().map(events -> judge.grade(question, events, expectedAnswer)).toList();
        assertThat(grades.stream().mapToInt(Grade::score).average().orElse(0)).as(grades.toString()).isGreaterThanOrEqualTo(0.8);
    }

    private List<Event> ask(String question) {
        return AgentRunner.ask(ticketingAgent, UUID.randomUUID().toString(), question);
    }
}
