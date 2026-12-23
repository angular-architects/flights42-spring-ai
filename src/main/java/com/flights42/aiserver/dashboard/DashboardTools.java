package com.flights42.aiserver.dashboard;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.agui.community.core.event.ToolCallArgsEvent;
import com.agui.community.core.event.ToolCallEndEvent;
import com.agui.community.core.event.ToolCallResultEvent;
import com.agui.community.core.event.ToolCallStartEvent;
import com.agui.community.core.message.Role;
import com.flights42.aiserver.a2ui.A2ui;
import com.flights42.aiserver.agui.RunContext;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class DashboardTools {

    private final DashboardCompiler compiler;

    public DashboardTools(DashboardCompiler compiler) {
        this.compiler = compiler;
    }

    /** returnDirect: the dashboard is the answer, there is nothing left for the model to say. */
    @Tool(returnDirect = true, description = """
            Render the Flight42 dashboard from a compact spec.
            The server compiles the tiles into the final user interface; you never produce A2UI directly.
            Tiles render in the order you list them. Use proper city names (e.g. "Graz", "Hamburg"), never airport codes.
            """)
    public Map<String, Object> renderDashboard(
            @ToolParam(description = "The tiles of the dashboard.") List<DashboardTile> tiles, ToolContext toolContext) {
        var run = RunContext.from(toolContext);
        var dashboard = compiler.compile(tiles);

        // Lets the user see which data the dashboard is based on.
        dashboard.dataSteps().forEach(step -> sendAsToolCall(run, step));

        run.send(A2ui.toActivity(dashboard.surface().surfaceId(), dashboard.surface()));
        return Map.of("ok", true);
    }

    /** Shows a data source the compiler used like a tool call, although no model asked for it. */
    private static void sendAsToolCall(RunContext run, DashboardCompiler.DataStep step) {
        var json = JsonMapper.shared();
        var callId = "call-" + UUID.randomUUID();
        run.send(new ToolCallStartEvent(callId, step.name()));
        run.send(new ToolCallArgsEvent(callId, json.writeValueAsString(step.args())));
        run.send(new ToolCallEndEvent(callId));
        run.send(new ToolCallResultEvent(UUID.randomUUID().toString(), callId, json.writeValueAsString(step.result()), Role.TOOL, null, null));
    }
}
