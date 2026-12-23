package com.flights42.aiserver.travelplanner;

import java.util.List;

import org.springframework.ai.tool.annotation.ToolParam;

/** The rough plan the travel planner agent derives from the user's request. */
public record RoughPlan(String userPrompt, List<City> hotels, List<Leg> flights) {

    public record City(String city) {
    }

    public record Leg(
            @ToolParam(description = "Departure city (name, not IATA code).") String from,
            @ToolParam(description = "Destination city (name, not IATA code).") String to,
            @ToolParam(description = "Departure day as ISO date without time, e.g. \"2026-06-23\".") String date) {
    }
}
