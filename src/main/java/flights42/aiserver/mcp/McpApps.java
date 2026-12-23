package flights42.aiserver.mcp;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ClientCapabilities;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceRequest;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * MCP Apps: the tools of an MCP server come with their own user interface, a
 * web page the client shows in an iframe. This is the counterpart to AG-UI's
 * MCPAppsMiddleware for Node.js.
 *
 * Every call opens its own connection. Hence, the MCP server can be started
 * and restarted at any time.
 */
@Component
public class McpApps {

    private static final Logger log = LoggerFactory.getLogger(McpApps.class);

    private static final JsonMapper JSON = JsonMapper.shared();

    /** A request of the app in the iframe. */
    private record AppRequest(String method, Map<String, Object> params) {
    }

    private final String serverUrl;

    public McpApps(@Value("${flights42.mcp-server-url}") String serverUrl) {
        this.serverUrl = serverUrl;
    }

    /** The tools of the MCP server. Without the server, the agent works without them. */
    public List<ToolCallback> tools() {
        try (var client = connect()) {
            return client.listTools().tools().stream()
                    .<ToolCallback>map(tool -> new McpAppTool(tool, this))
                    .toList();
        }
        catch (RuntimeException e) {
            log.error("The MCP server at {} is not available", serverUrl, e);
            return List.of();
        }
    }

    CallToolResult callTool(CallToolRequest request) {
        try (var client = connect()) {
            return client.callTool(request);
        }
    }

    private ReadResourceResult readResource(ReadResourceRequest request) {
        try (var client = connect()) {
            return client.readResource(request);
        }
    }

    /**
     * The app only talks to the page around it. The page passes its requests on to
     * us as forwardedProps.__proxiedMCPRequest: loading the user interface and
     * calling tools. Empty if this is a normal message to the agent.
     */
    public Optional<Object> answerRequestOfApp(@Nullable Object forwardedProps) {
        if (!(forwardedProps instanceof Map<?, ?> props) || props.get("__proxiedMCPRequest") == null) {
            return Optional.empty();
        }

        var request = JSON.convertValue(props.get("__proxiedMCPRequest"), AppRequest.class);
        return Optional.of(switch (request.method()) {
            case "resources/read" -> readResource(JSON.convertValue(request.params(), ReadResourceRequest.class));
            case "tools/call" -> callTool(JSON.convertValue(request.params(), CallToolRequest.class));
            default -> throw new IllegalArgumentException("An MCP App must not call " + request.method());
        });
    }

    private McpSyncClient connect() {
        var uiSupport = Map.of("io.modelcontextprotocol/ui", Map.<String, Object>of("mimeTypes", List.of("text/html;profile=mcp-app")));
        var client = McpClient.sync(HttpClientStreamableHttpTransport.builder(serverUrl).build())
                .capabilities(ClientCapabilities.builder().extensions(uiSupport).build())
                .build();
        client.initialize();
        return client;
    }
}
