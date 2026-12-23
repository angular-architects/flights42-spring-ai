package com.flights42.aiserver.agents;

import com.flights42.aiserver.agui.AgUiAgent;
import com.flights42.aiserver.hotels.HotelTools;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class HotelAgentConfig {

    /** Runs the tools on its own (Spring AI's default); see HotelAgentTool. */
    @Bean
    ChatClient hotelChatClient(ChatClient.Builder builder, HotelTools hotels) {
        return builder.defaultSystem(Prompts.load("hotel-agent")).defaultTools(hotels).build();
    }

    @Bean
    AgUiAgent hotelAgent(ChatClient.Builder builder, HotelTools hotels) {
        return new AgUiAgent(builder.defaultSystem(Prompts.load("hotel-agent")).build()).tools(hotels);
    }
}
