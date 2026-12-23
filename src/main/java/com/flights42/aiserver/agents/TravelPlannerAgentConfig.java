package com.flights42.aiserver.agents;

import com.flights42.aiserver.agui.AgUiAgent;
import com.flights42.aiserver.travelplanner.PackageTourTools;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class TravelPlannerAgentConfig {

    /**
     * Derives a rough plan from the user's request, runs the package tour workflow
     * with it and renders the result with the client's widgets.
     */
    @Bean
    AgUiAgent travelPlannerAgent(ChatClient.Builder builder, PackageTourTools packageTour) {
        var chatClient = builder
                .defaultSystem(Prompts.load("travel-planner-agent"))
                .defaultOptions(OpenAiResponsesChatOptions.builder().reasoningEffort("medium"))
                .build();

        return new AgUiAgent(chatClient).tools(packageTour);
    }
}
