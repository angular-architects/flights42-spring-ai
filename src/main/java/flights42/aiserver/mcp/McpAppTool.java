package flights42.aiserver.mcp;

import java.util.Map;

import com.agui.community.core.event.ActivitySnapshotEvent;
import flights42.aiserver.agui.RunContext;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.metadata.ToolMetadata;

/** A tool of an MCP server. If it has a user interface, the client is told to show it. */
class McpAppTool implements ToolCallback {

    private static final JsonMapper JSON = JsonMapper.shared();

    private final ToolDefinition definition;

    private final McpApps mcpApps;

    /** Where the MCP server offers the user interface, e.g. ui://hotels/results.html. */
    private final @Nullable String uiUri;

    McpAppTool(Tool tool, McpApps mcpApps) {
        this.definition = McpToolUtils.createToolDefinition(tool.name(), tool);
        this.mcpApps = mcpApps;
        this.uiUri = uiUri(tool);
    }

    private static @Nullable String uiUri(Tool tool) {
        return tool.meta() != null && tool.meta().get("ui") instanceof Map<?, ?> ui ? (String) ui.get("resourceUri") : null;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return definition;
    }

    /** The user interface is the answer, so the model does not need to add anything. */
    @Override
    public ToolMetadata getToolMetadata() {
        return ToolMetadata.builder().returnDirect(uiUri != null).build();
    }

    @Override
    public String call(String toolInput) {
        throw new UnsupportedOperationException("This tool needs a ToolContext.");
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            var arguments = JSON.readValue(toolInput, new TypeReference<Map<String, Object>>() { });
            var result = mcpApps.callTool(new CallToolRequest(definition.name(), arguments));

            if (uiUri != null) {
                var run = RunContext.from(toolContext);
                // The client loads the user interface on its own, see McpApps.answerRequestOfApp.
                // It insists on a serverHash, which tells several MCP servers apart. We only have one.
                var content = Map.of("resourceUri", uiUri, "toolInput", arguments, "result", result,
                        "serverId", "hotels", "serverHash", "hotels");
                run.send(new ActivitySnapshotEvent("mcp-app-" + run.toolCallId(), "mcp-apps", content, true, null, null));
            }
            return JSON.writeValueAsString(result);
        }
        catch (RuntimeException e) {
            throw new ToolExecutionException(definition, e);
        }
    }
}
