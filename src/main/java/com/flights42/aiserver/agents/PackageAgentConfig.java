package com.flights42.aiserver.agents;

import com.flights42.aiserver.agui.AgUiAgent;
import com.flights42.aiserver.travelplanner.PackageTourTools;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class PackageAgentConfig {

    /** A plain-text variant of the travel planner (not used by the Angular client). */
    @Bean
    AgUiAgent packageAgent(ChatClient.Builder builder, PackageTourTools packageTour) {
        return new AgUiAgent(builder.defaultSystem(Prompts.load("package-agent")).build()).tools(packageTour);
    }
}
