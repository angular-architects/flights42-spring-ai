package com.flights42.aiserver.travelplanner;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.flights42.aiserver.agui.RunContext;
import com.flights42.aiserver.flights.Flight;
import com.flights42.aiserver.hotels.Hotel;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Tools to change the travel plan. The plan itself is AG-UI shared state: it
 * comes from the client with the request and goes back at the end of the run.
 */
@Component
public class TravelPlanTools {

    @Tool(description = """
            Returns the current travel plan: { summary, flights, hotels }. The plan shown above the
            conversation is a snapshot from the start of your turn — call this tool to see the
            current state after you changed the plan, and to verify it.
            """)
    public TravelPlan getTravelPlan(ToolContext toolContext) {
        return RunContext.from(toolContext).plan();
    }

    @Tool(description = """
            Replaces the ENTIRE travel plan with a new, fully consistent one (flights in travel
            order + one hotel per overnight city). Use this whenever a change affects more than one
            item or the city sequence — e.g. changing a flight leg that also changes the destination
            city (a hotel must be swapped) or the connecting/return flight. Build the complete new
            plan first (search any new flights/hotels), then commit it here in one go.
            Only call on explicit user request.
            """)
    public Map<String, Object> setTravelPlan(
            @ToolParam(description = "The complete list of flights, in travel order.") List<Flight> flights,
            @ToolParam(description = "The complete list of hotels, one per overnight city.") List<Hotel> hotels,
            @ToolParam(required = false, description = "Optional new summary. If omitted, the current summary is kept.") @Nullable String summary,
            ToolContext toolContext) {
        var current = RunContext.from(toolContext).plan();
        commit(toolContext, new TravelPlan(summary == null ? current.summary() : summary, flights, hotels));
        return Map.of("flights", flights.size(), "hotels", hotels.size());
    }

    @Tool(description = "Adds a flight to the current travel plan. Only call this when the user explicitly asks to add a flight to the plan.")
    public Map<String, Object> addFlightToPlan(
            @ToolParam(description = "The flight to add to the plan") Flight flight, ToolContext toolContext) {
        var plan = RunContext.from(toolContext).plan();
        var flights = replace(plan.flights(), flight.id(), flight);
        if (!flights.contains(flight)) {
            flights.add(flight);
        }
        commit(toolContext, plan.withFlights(flights));
        return Map.of("added", flight.id());
    }

    @Tool(description = "Removes a flight from the current travel plan by its id. Only call this when the user explicitly asks to remove a flight.")
    public Map<String, Object> removeFlightFromPlan(
            @ToolParam(description = "Id of the flight to remove from the plan") int flightId, ToolContext toolContext) {
        var plan = RunContext.from(toolContext).plan();
        commit(toolContext, plan.withFlights(plan.flights().stream().filter(f -> f.id() != flightId).toList()));
        return Map.of("removed", flightId);
    }

    @Tool(description = "Replaces a flight in the current travel plan with another one. Use this when the user wants a different flight instead of the current one on a route. Only call on explicit request.")
    public Map<String, Object> replaceFlightInPlan(
            @ToolParam(description = "Id of the flight currently in the plan that should be replaced") int oldFlightId,
            @ToolParam(description = "The new flight to use instead") Flight flight, ToolContext toolContext) {
        var plan = RunContext.from(toolContext).plan();
        commit(toolContext, plan.withFlights(replace(plan.flights(), oldFlightId, flight)));
        return Map.of("replaced", oldFlightId, "with", flight.id());
    }

    @Tool(description = "Adds a hotel to the current travel plan, or replaces the existing hotel for the same city (the plan holds at most one hotel per city). Use this both for adding a hotel and for swapping a city's hotel for a different one. Only call when the user explicitly asks for it.")
    public Map<String, Object> addHotelToPlan(
            @ToolParam(description = "The hotel to add to the plan") Hotel hotel, ToolContext toolContext) {
        var plan = RunContext.from(toolContext).plan();
        var hotels = new ArrayList<>(plan.hotels());
        hotels.removeIf(h -> h.city().equals(hotel.city()));
        hotels.add(hotel);
        commit(toolContext, plan.withHotels(hotels));
        return Map.of("added", hotel.id());
    }

    @Tool(description = "Removes a hotel from the current travel plan by its id. Only call this when the user explicitly asks to remove a hotel.")
    public Map<String, Object> removeHotelFromPlan(
            @ToolParam(description = "Id of the hotel to remove from the plan") String hotelId, ToolContext toolContext) {
        var plan = RunContext.from(toolContext).plan();
        commit(toolContext, plan.withHotels(plan.hotels().stream().filter(h -> !h.id().equals(hotelId)).toList()));
        return Map.of("removed", hotelId);
    }

    private static List<Flight> replace(List<Flight> flights, int id, Flight replacement) {
        var result = new ArrayList<>(flights);
        result.replaceAll(flight -> flight.id() == id ? replacement : flight);
        return result;
    }

    private static void commit(ToolContext toolContext, TravelPlan plan) {
        RunContext.from(toolContext).setPlan(plan.withHotelsSortedByRoute());
    }
}
