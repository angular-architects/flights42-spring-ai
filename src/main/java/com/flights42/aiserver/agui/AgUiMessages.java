package com.flights42.aiserver.agui;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import com.agui.community.spring.server.core.JacksonSerializer;
import com.agui.community.core.serialization.Serializer;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.content.Media;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.MimeType;

/** Translates AG-UI messages into the ones of Spring AI. */
@Configuration
class AgUiMessages {

    // The AG-UI SDK only knows user messages with plain text. For a message with
    // images, the client sends a list of parts instead. We keep that list as
    // JSON in the text and mark it with this prefix.
    private static final String PARTS_PREFIX = "ag-ui-parts:";

    static List<Message> toSpringAi(List<com.agui.community.core.message.Message> messages) {
        var result = new ArrayList<Message>();
        for (var message : messages) {
            switch (message) {
                case com.agui.community.core.message.UserMessage user -> result.add(userMessage(user.content()));
                case com.agui.community.core.message.DeveloperMessage developer -> result.add(new UserMessage(developer.content()));
                case com.agui.community.core.message.SystemMessage system -> result.add(new SystemMessage(system.content()));
                case com.agui.community.core.message.AssistantMessage assistant -> result.add(assistantMessage(assistant));
                case com.agui.community.core.message.ToolMessage tool -> result.add(toolResult(tool.toolCallId(), "", tool.content()));
                case com.agui.community.core.message.ReasoningMessage _ -> { }
            }
        }
        return result;
    }

    static ToolResponseMessage toolResult(String toolCallId, String toolName, String result) {
        return ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse(toolCallId, toolName, result)))
                .build();
    }

    private static AssistantMessage assistantMessage(com.agui.community.core.message.AssistantMessage message) {
        var toolCalls = message.toolCalls().stream()
                .map(call -> new AssistantMessage.ToolCall(call.id(), "function", call.function().name(), call.function().arguments()))
                .toList();
        return AssistantMessage.builder().content(message.content()).toolCalls(toolCalls).build();
    }

    private static UserMessage userMessage(String content) {
        if (!content.startsWith(PARTS_PREFIX)) {
            return new UserMessage(content);
        }

        var text = new StringBuilder();
        var images = new ArrayList<Media>();
        for (var part : JsonMapper.shared().readTree(content.substring(PARTS_PREFIX.length()))) {
            switch (part.path("type").asString("")) {
                case "text" -> text.append(part.path("text").asString(""));
                case "image" -> images.add(image(part.path("source")));
                default -> throw new IllegalArgumentException("Unsupported message part: " + part.path("type"));
            }
        }
        return UserMessage.builder().text(text.toString()).media(images).build();
    }

    // { type: "data", value: <base64>, mimeType } or { type: "url", value, mimeType? }
    private static Media image(JsonNode source) {
        var mimeType = source.path("mimeType").asString("image/png");
        var value = source.path("value").asString("");
        var uri = source.path("type").asString("").equals("url") ? value : "data:" + mimeType + ";base64," + value;
        return new Media(MimeType.valueOf(mimeType), URI.create(uri));
    }

    /** Replaces the SDK's default serializer (see PARTS_PREFIX). */
    @Bean
    Serializer agUiSerializer() {
        var mapper = new ObjectMapper()
                .addMixIn(com.agui.community.core.message.UserMessage.class, UserMessageMixin.class);
        return new JacksonSerializer(mapper);
    }

    private abstract static class UserMessageMixin {

        @JsonDeserialize(using = UserContentDeserializer.class)
        String content;
    }

    static class UserContentDeserializer extends JsonDeserializer<String> {

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            return parser.isExpectedStartArrayToken()
                    ? PARTS_PREFIX + parser.readValueAsTree()
                    : parser.getValueAsString();
        }
    }
}
