package com.flights42.aiserver.bookings;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListSet;

import org.springframework.stereotype.Component;

/** The ids of the flights the (single demo) passenger has booked. */
@Component
public class BookingStore {

    private final Set<Integer> bookedIds = new ConcurrentSkipListSet<>(List.of(1, 2, 50, 516));

    public Collection<Integer> bookedIds() {
        return List.copyOf(bookedIds);
    }

    public boolean isBooked(int flightId) {
        return bookedIds.contains(flightId);
    }

    public void add(int flightId) {
        bookedIds.add(flightId);
    }

    public void remove(int flightId) {
        bookedIds.remove(flightId);
    }
}
