package com.flights42.aiserver.hotels;

import org.springframework.ai.tool.annotation.ToolParam;

public record Hotel(
        @ToolParam(description = "Stable hotel id (e.g. \"grand-palace\")") String id,
        @ToolParam(description = "Full hotel name including the city") String name,
        @ToolParam(description = "Star rating from 1 to 5") int stars,
        @ToolParam(description = "Hotel image URL copied verbatim from the findHotels result (e.g. \"/assets/hotels/grand-palace.svg\"). Never invent or rewrite it.") String imageUrl,
        @ToolParam(description = "City the hotel is located in") String city) {
}
