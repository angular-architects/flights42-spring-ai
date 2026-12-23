package com.flights42.aiserver.flights;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class FlightTools {

    private final FlightApi flightApi;

    public FlightTools(FlightApi flightApi) {
        this.flightApi = flightApi;
    }

    @Tool(description = """
            Searches public flight data between two cities and returns the matching flights.
            For the search parameters, use city names with the first letter in upper case (e.g. "Graz", "Hamburg"). NEVER use airport codes.
            When the user mentions a specific day, filter the result locally by ISO date prefix (YYYY-MM-DD) on the returned flights.
            """)
    public FlightList searchFlights(
            @ToolParam(description = "Departure city name, e.g. \"Graz\"") String from,
            @ToolParam(description = "Destination city name, e.g. \"Hamburg\"") String to,
            @ToolParam(required = false, description = "Optional ISO date without time, e.g. \"2026-06-23\".") @Nullable String date) {
        return new FlightList(flightApi.search(from, to, date));
    }
}
