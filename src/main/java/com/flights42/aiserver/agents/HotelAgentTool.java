package com.flights42.aiserver.agents;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/** Offers the hotel agent to other agents: a sub-agent is just another tool. */
@Component
class HotelAgentTool {

    private final ChatClient hotelAgent;

    HotelAgentTool(@Qualifier("hotelChatClient") ChatClient hotelAgent) {
        this.hotelAgent = hotelAgent;
    }

    @Tool(name = "hotelAgent", description = "Searches hotels in a city and returns the hotel options (id, name, stars, imageUrl, city).")
    public String findHotels(@ToolParam(description = "The request for the hotel agent, including the city.") String query) {
        return hotelAgent.prompt().user(query).call().content();
    }
}
