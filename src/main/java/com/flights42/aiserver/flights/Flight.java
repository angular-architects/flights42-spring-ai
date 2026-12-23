package com.flights42.aiserver.flights;

import org.springframework.ai.tool.annotation.ToolParam;

public record Flight(
        int id,
        @ToolParam(description = "Departure city (city name, no code)") String from,
        @ToolParam(description = "Arrival city (city name, no code)") String to,
        @ToolParam(description = """
                Full ISO date-time including the time, e.g. "2026-06-24T08:20:00.000Z".
                When copying a flight, take this value verbatim from the source flight;
                never shorten it to a date without a time.
                """) String date,
        @ToolParam(description = "Delay in minutes (0 if on time)") int delay) {

    /** The date without the time, e.g. "2026-06-24". */
    public String day() {
        return date.substring(0, 10);
    }
}
