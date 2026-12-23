package flights42.aiserver.agui;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Flow;

import com.agui.community.core.agent.Agent;
import com.agui.community.core.agent.RunAgentInput;
import com.agui.community.core.event.Event;
import flights42.aiserver.mcp.McpApps;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.adapter.JdkFlowAdapter;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;

/**
 * An agent the Angular client can talk to. The AG-UI SDK serves every bean of
 * this type under POST /ag-ui/{bean name} and streams its events to the client.
 *
 * The ChatClient holds the system prompt, the model options and the guardrails.
 * What happens during a run is described in {@link AgentRun}.
 */
public class AgUiAgent implements Agent {

    private static final Logger log = LoggerFactory.getLogger(AgUiAgent.class);

    final ChatClient chatClient;

    final Map<String, ToolCallback> tools = new LinkedHashMap<>();

    @Nullable ConversationStore conversations;

    boolean a2uiUserActions;

    boolean sharedTravelPlan;

    @Nullable McpApps mcpApps;

    public AgUiAgent(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /** Adds the @Tool methods of the given beans. */
    public AgUiAgent tools(Object... toolBeans) {
        Arrays.stream(ToolCallbacks.from(toolBeans))
                .forEach(tool -> tools.put(tool.getToolDefinition().name(), tool));
        return this;
    }

    /** The client only sends new messages; the server keeps the conversation. */
    public AgUiAgent withServerMemory() {
        conversations = new ConversationStore();
        return this;
    }

    /** Clicks in an A2UI surface reach the model as additional user messages. */
    public AgUiAgent withA2uiUserActions() {
        a2uiUserActions = true;
        return this;
    }

    /** The travel plan is AG-UI state shared between client and agent. */
    public AgUiAgent withSharedTravelPlan() {
        sharedTravelPlan = true;
        return this;
    }

    /** Adds the tools of an MCP server that show their own user interface. */
    public AgUiAgent withMcpApps(McpApps mcpApps) {
        this.mcpApps = mcpApps;
        return this;
    }

    @Override
    public Flow.Publisher<Event> run(RunAgentInput input) {
        var events = Flux.<Event>create(sink -> {
            new AgentRun(this, input, event -> {
                if (sink.isCancelled()) {
                    throw new IllegalStateException("The client has closed the connection.");
                }
                sink.next(event);
            }).execute();
            sink.complete();
        });

        // The run blocks, so it gets its own thread. An error ends up as RUN_ERROR at the client.
        return JdkFlowAdapter.publisherToFlowPublisher(events
                .doOnError(error -> log.error("The agent run failed", error))
                .subscribeOn(Schedulers.boundedElastic()));
    }
}
