package flights42.aiserver.mcp;

import java.util.List;
import java.util.Map;

import com.agui.community.core.agent.RunAgentInput;
import com.agui.community.core.event.ActivitySnapshotEvent;
import com.agui.community.core.event.RunFinishedEvent;
import flights42.aiserver.StubChatModel;
import flights42.aiserver.agui.AgUiAgent;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.Test;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;

import static flights42.aiserver.AgentRunner.ask;
import static flights42.aiserver.AgentRunner.only;
import static flights42.aiserver.AgentRunner.run;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.MAP;

class McpAppsTests {

    private static final Map<String, Object> HOTELS = Map.of("city", "Rome");

    /** Answers without an MCP server. */
    private static class StubMcpApps extends McpApps {

        private final Map<String, Object> meta;

        StubMcpApps(Map<String, Object> meta) {
            super("http://localhost:1"); // nobody listens here
            this.meta = meta;
        }

        @Override
        public List<ToolCallback> tools() {
            var schema = Map.<String, Object>of("type", "object", "properties", Map.of("city", Map.of("type", "string")));
            return List.of(new McpAppTool(new Tool("findHotels", null, "Finds hotels", schema, null, null, meta), this));
        }

        @Override
        CallToolResult callTool(CallToolRequest request) {
            return new CallToolResult(List.of(new TextContent("1 hotel found")), false, request.arguments(), null);
        }
    }

    private final StubChatModel model = new StubChatModel();

    @Test
    void showsTheUserInterfaceAndEndsTheRun() {
        model.callTool("c1", "findHotels", "{\"city\":\"Rome\"}");

        var events = ask(agent(new StubMcpApps(Map.of("ui", Map.of("resourceUri", "ui://hotels")))), "t", "Hotels in Rome?");

        var activity = only(events, ActivitySnapshotEvent.class).getFirst();
        assertThat(activity.activityType()).isEqualTo("mcp-apps");
        assertThat(activity.content()).asInstanceOf(MAP)
                .containsEntry("resourceUri", "ui://hotels").containsEntry("toolInput", HOTELS).containsKeys("result", "serverHash");
        assertThat(model.prompts).hasSize(1);
    }

    @Test
    void continuesAfterAToolWithoutUserInterface() {
        model.callTool("c1", "findHotels", "{\"city\":\"Rome\"}").answerText("One hotel");

        var events = ask(agent(new StubMcpApps(null)), "t", "Hotels in Rome?");

        assertThat(only(events, ActivitySnapshotEvent.class)).isEmpty();
        assertThat(model.prompts).hasSize(2);
    }

    @Test
    void worksWithoutTheMcpServer() {
        model.answerText("Hello");

        var events = ask(agent(new McpApps("http://localhost:1")), "t", "Hi");

        assertThat(only(events, RunFinishedEvent.class)).hasSize(1);
    }

    @Test
    void doesNotPassRequestsOfTheAppToTheModel() {
        var request = Map.of("__proxiedMCPRequest", Map.of("method", "tools/call", "params", Map.of("name", "findHotels", "arguments", HOTELS)));

        run(agent(new StubMcpApps(null)), new RunAgentInput("t", "r", null, List.of(), List.of(), List.of(), request, List.of()));

        assertThat(model.prompts).isEmpty();
    }

    private AgUiAgent agent(McpApps mcpApps) {
        return new AgUiAgent(ChatClient.builder(model).build()).withServerMemory().withMcpApps(mcpApps);
    }
}
