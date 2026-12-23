package com.flights42.aiserver.evals;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import com.agui.community.core.event.Event;
import com.agui.community.core.event.TextMessageContentEvent;
import com.agui.community.core.event.ToolCallArgsEvent;
import com.agui.community.core.event.ToolCallResultEvent;
import com.agui.community.core.event.ToolCallStartEvent;

import org.springframework.ai.chat.client.ChatClient;

/** LLM as a judge: another model call decides whether an answer matches the expected one. */
class AnswerJudge {

    record Grade(String reason, int score) {
    }

    private final ChatClient chatClient;

    AnswerJudge(ChatClient.Builder builder) {
        this.chatClient = builder.defaultSystem("You grade the answers of a flight booking assistant.").build();
    }

    Grade grade(String question, List<Event> answer, String expectedAnswer) {
        return chatClient.prompt()
                .user("""
                        The assistant answers by calling tools, so its answer consists
                        of its text, its tool calls and their results.

                        Question: %s
                        Expected answer: %s
                        Answer:
                        %s

                        Score 1 if the answer matches the expected answer, otherwise 0.
                        """.formatted(question, expectedAnswer, render(answer)))
                .call()
                .entity(Grade.class);
    }

    private static String render(List<Event> events) {
        return events.stream()
                .map(event -> switch (event) {
                    case TextMessageContentEvent text -> text.delta();
                    case ToolCallStartEvent call -> "\nTool call " + call.toolCallName() + ": ";
                    case ToolCallArgsEvent args -> args.delta();
                    case ToolCallResultEvent result -> "\nTool result: " + result.content() + "\n";
                    default -> null;
                })
                .filter(Objects::nonNull)
                .collect(Collectors.joining());
    }
}
