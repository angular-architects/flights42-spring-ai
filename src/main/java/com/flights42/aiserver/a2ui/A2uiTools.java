package com.flights42.aiserver.a2ui;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.flights42.aiserver.agui.RunContext;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Lets the model write a user interface on its own. */
@Component
public class A2uiTools {

    @Tool(name = "render_a2ui", description = "Render a custom A2UI surface. Follow the A2UI Protocol Instructions in the system prompt.")
    public A2ui.Surface renderA2ui(
            @ToolParam(description = "All components of the surface as a flat list. Exactly one component has the id \"root\".")
            List<Map<String, Object>> components,
            @ToolParam(required = false, description = "Optional initial data model for bound inputs, e.g. {\"form\": {\"from\": \"\", \"to\": \"\"}}.")
            @Nullable Map<String, Object> dataModel,
            ToolContext toolContext) {
        var run = RunContext.from(toolContext);
        var surface = A2ui.createSurface("main_" + UUID.randomUUID(), components, dataModel);

        run.send(A2ui.toActivity("a2ui-surface-" + run.toolCallId(), surface));
        return surface;
    }
}
