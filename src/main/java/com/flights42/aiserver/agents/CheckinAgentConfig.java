package com.flights42.aiserver.agents;

import com.flights42.aiserver.agui.AgUiAgent;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class CheckinAgentConfig {

    /**
     * No server tools: the agent reads the ticket image (the model needs vision)
     * and fills the check-in form via the client tool fillCheckinForm.
     */
    @Bean
    AgUiAgent checkinAgent(ChatClient.Builder builder) {
        return new AgUiAgent(builder.defaultSystem(Prompts.load("checkin-agent")).build());
    }
}
