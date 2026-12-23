package com.flights42.aiserver.travelplanner;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.flights42.aiserver.flights.Flight;
import com.flights42.aiserver.hotels.Hotel;
import tools.jackson.databind.json.JsonMapper;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * The final plan. The Angular client shows it and shares it with the travel
 * refinement agent as AG-UI state.
 */
public record TravelPlan(
        @ToolParam(description = "Short summary of the trip in the user's language.") String summary,
        @ToolParam(description = "The chosen flights, in travel order.") List<Flight> flights,
        @ToolParam(description = "The chosen hotels, one per overnight city.") List<Hotel> hotels) {

    public static final TravelPlan EMPTY = new TravelPlan("", List.of(), List.of());

    public TravelPlan {
        summary = summary == null ? "" : summary;
        flights = flights == null ? List.of() : List.copyOf(flights);
        hotels = hotels == null ? List.of() : List.copyOf(hotels);
    }

    /** Reads the AG-UI state the client has sent. */
    public static TravelPlan fromState(@Nullable Object state) {
        return state instanceof Map ? JsonMapper.shared().convertValue(state, TravelPlan.class) : EMPTY;
    }

    public TravelPlan withFlights(List<Flight> flights) {
        return new TravelPlan(summary, flights, hotels);
    }

    public TravelPlan withHotels(List<Hotel> hotels) {
        return new TravelPlan(summary, flights, hotels);
    }

    /** Hotels in the order the route reaches their cities. */
    public TravelPlan withHotelsSortedByRoute() {
        var cities = flights.stream().map(Flight::to).toList();
        var byArrival = Comparator.comparingInt((Hotel hotel) ->
                cities.contains(hotel.city()) ? cities.indexOf(hotel.city()) : Integer.MAX_VALUE);
        return withHotels(hotels.stream().sorted(byArrival).toList());
    }
}
