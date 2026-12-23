package com.flights42.aiserver.agents;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class PlanFinalizerAgentConfig {

    /**
     * Last step of the package tour workflow: picks the concrete flights and
     * hotels. Only used on the server, so a plain ChatClient is enough.
     */
    @Bean
    ChatClient planFinalizerAgent(ChatClient.Builder builder, AdvancedModel advancedModel) {
        return builder
                .defaultSystem(Prompts.load("plan-finalizer-agent"))
                .defaultOptions(advancedModel.options().reasoningEffort("high"))
                .build();
    }
}
