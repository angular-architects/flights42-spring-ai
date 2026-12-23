package com.flights42.aiserver.agui;

import com.agui.community.core.tool.Tool;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * A tool that runs in the browser. The model needs to know its definition, but
 * the server never calls it: the run ends and the client starts a new one with
 * the result.
 */
record ClientTool(ToolDefinition definition) implements ToolCallback {

    static ClientTool of(Tool tool) {
        return new ClientTool(ToolDefinition.builder()
                .name(tool.name())
                .description(tool.description())
                .inputSchema(JsonMapper.shared().writeValueAsString(tool.parameters()))
                .build());
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return definition;
    }

    @Override
    public String call(String toolInput) {
        throw new UnsupportedOperationException(definition.name() + " runs in the browser.");
    }
}
