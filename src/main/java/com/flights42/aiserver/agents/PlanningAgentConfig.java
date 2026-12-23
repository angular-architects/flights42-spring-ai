package com.flights42.aiserver.agents;

import com.flights42.aiserver.agui.AgUiAgent;
import com.flights42.aiserver.bookings.BookedFlightsTool;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class PlanningAgentConfig {

    /** Drafts plans together with the user; the ticketing agent executes them. */
    @Bean
    AgUiAgent planningAgent(ChatClient.Builder builder, AdvancedModel advancedModel, BookedFlightsTool bookedFlights) {
        var chatClient = builder
                .defaultSystem(Prompts.load("planning-agent"))
                .defaultOptions(advancedModel.options())
                .build();

        return new AgUiAgent(chatClient).tools(bookedFlights).withServerMemory();
    }
}
