package com.flights42.aiserver.agents;

import com.flights42.aiserver.agui.AgUiAgent;
import com.flights42.aiserver.flights.FlightTools;
import com.flights42.aiserver.hotels.HotelTools;
import com.flights42.aiserver.travelplanner.TravelPlanTools;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class TravelRefinementAgentConfig {

    /** Refines the travel plan in a chat. The plan is AG-UI shared state. */
    @Bean
    AgUiAgent travelRefinementAgent(ChatClient.Builder builder, AdvancedModel advancedModel, FlightTools flights,
            HotelTools hotels, TravelPlanTools plan) {
        var chatClient = builder
                .defaultSystem(Prompts.load("travel-refinement-agent"))
                .defaultOptions(advancedModel.options().reasoningEffort("high"))
                .build();

        return new AgUiAgent(chatClient)
                .tools(flights, hotels, plan)
                .withServerMemory()
                .withSharedTravelPlan();
    }
}
