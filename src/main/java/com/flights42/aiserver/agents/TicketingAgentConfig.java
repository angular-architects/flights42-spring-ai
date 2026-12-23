package com.flights42.aiserver.agents;

import com.flights42.aiserver.a2ui.A2uiTools;
import com.flights42.aiserver.agui.AgUiAgent;
import com.flights42.aiserver.bookings.BookedFlightsTool;
import com.flights42.aiserver.bookings.BookingTools;
import com.flights42.aiserver.guards.BlockedWordsGuard;
import com.flights42.aiserver.guards.TopicGuard;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.decision.DecisionModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class TicketingAgentConfig {

    @Bean
    AgUiAgent ticketingAgent(ChatClient.Builder builder, DecisionModel decisionModel, BookedFlightsTool bookedFlights,
            BookingTools bookings, A2uiTools a2ui, HotelAgentTool hotelAgent) {
        var chatClient = builder
                .defaultSystem(Prompts.load("ticketing-agent", "a2ui-instructions"))
                .defaultAdvisors(new BlockedWordsGuard(), TopicGuard.create(decisionModel))
                .build();

        return new AgUiAgent(chatClient)
                .tools(bookedFlights, bookings, a2ui, hotelAgent)
                .withServerMemory()
                .withA2uiUserActions();
    }
}
