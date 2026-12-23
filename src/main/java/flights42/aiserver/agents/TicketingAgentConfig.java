package flights42.aiserver.agents;

import flights42.aiserver.a2ui.A2uiTools;
import flights42.aiserver.agui.AgUiAgent;
import flights42.aiserver.bookings.BookedFlightsTool;
import flights42.aiserver.bookings.BookingTools;
import flights42.aiserver.guards.BlockedWordsGuard;
import flights42.aiserver.guards.TopicGuard;
import flights42.aiserver.mcp.McpApps;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.decision.DecisionModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class TicketingAgentConfig {

    /** With the feature flag, the hotels come from an MCP server instead of the hotel agent. */
    @Bean
    AgUiAgent ticketingAgent(ChatClient.Builder builder, DecisionModel decisionModel, BookedFlightsTool bookedFlights,
            BookingTools bookings, A2uiTools a2ui, HotelAgentTool hotelAgent,
            McpApps mcpApps, @Value("${flights42.use-mcp}") boolean useMcp) {
        var hotelsPrompt = useMcp ? "ticketing-hotels-mcp" : "ticketing-hotels";
        var chatClient = builder
                .defaultSystem(Prompts.load("ticketing-agent", hotelsPrompt, "a2ui-instructions"))
                .defaultAdvisors(new BlockedWordsGuard(), TopicGuard.create(decisionModel))
                .build();

        var agent = new AgUiAgent(chatClient)
                .tools(bookedFlights, bookings, a2ui)
                .withServerMemory()
                .withA2uiUserActions();

        return useMcp ? agent.withMcpApps(mcpApps) : agent.tools(hotelAgent);
    }
}
