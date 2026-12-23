package com.flights42.aiserver.agents;

import com.flights42.aiserver.agui.AgUiAgent;
import com.flights42.aiserver.dashboard.DashboardTools;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class DashboardAgentConfig {

    /**
     * The model only chooses the tiles; the server builds the user interface from
     * them (see DashboardCompiler). That is faster and more reliable than letting
     * the model write the whole A2UI surface.
     */
    @Bean
    AgUiAgent dashboardAgent(ChatClient.Builder builder, DashboardTools dashboard) {
        return new AgUiAgent(builder.defaultSystem(Prompts.load("dashboard-agent")).build())
                .tools(dashboard)
                .withA2uiUserActions();
    }
}
