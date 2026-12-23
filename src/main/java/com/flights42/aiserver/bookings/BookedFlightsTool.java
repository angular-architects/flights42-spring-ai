package com.flights42.aiserver.bookings;

import com.flights42.aiserver.flights.FlightApi;
import com.flights42.aiserver.flights.FlightList;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

@Component
public class BookedFlightsTool {

    private final BookingStore store;

    private final FlightApi flightApi;

    public BookedFlightsTool(BookingStore store, FlightApi flightApi) {
        this.store = store;
        this.flightApi = flightApi;
    }

    @Tool(name = "findBookedFlightsTool", description = "Returns the flights that are already booked by the current passenger.")
    public FlightList findBookedFlights() {
        return new FlightList(flightApi.findByIds(store.bookedIds()));
    }
}
