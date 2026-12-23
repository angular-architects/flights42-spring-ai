package com.flights42.aiserver.bookings;

import com.flights42.aiserver.flights.FlightApi;
import com.flights42.aiserver.flights.FlightList;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Plain REST endpoints the Angular client uses next to the agents
 * (e.g. for "Undo" on the booking cards).
 */
@RestController
@RequestMapping("/bookings")
public class BookingController {

    private final BookingStore store;

    private final FlightApi flightApi;

    public BookingController(BookingStore store, FlightApi flightApi) {
        this.store = store;
        this.flightApi = flightApi;
    }

    @GetMapping
    public FlightList findAll() {
        return new FlightList(flightApi.findByIds(store.bookedIds()));
    }

    @PostMapping("/{flightId}")
    public ResponseEntity<BookingResult> book(@PathVariable int flightId) {
        if (store.isBooked(flightId)) {
            return failure(HttpStatus.CONFLICT, "ALREADY_BOOKED", "Flight " + flightId + " is already booked.");
        }

        var flight = flightApi.findById(flightId);
        if (flight.isEmpty()) {
            return failure(HttpStatus.NOT_FOUND, "NOT_FOUND", "Flight " + flightId + " does not exist.");
        }

        store.add(flightId);
        return ResponseEntity.ok(BookingResult.success("Booked flight " + flightId + ".", flight.get()));
    }

    @DeleteMapping("/{flightId}")
    public ResponseEntity<BookingResult> cancel(@PathVariable int flightId) {
        if (!store.isBooked(flightId)) {
            return failure(HttpStatus.NOT_FOUND, "NOT_BOOKED", "Flight " + flightId + " is not booked.");
        }

        var flight = flightApi.findById(flightId);
        store.remove(flightId);

        return flight
                .map(f -> ResponseEntity.ok(BookingResult.success("Cancelled flight " + flightId + ".", f)))
                .orElseGet(() -> failure(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Flight " + flightId + " could not be loaded after cancellation."));
    }

    private static ResponseEntity<BookingResult> failure(HttpStatus status, String code, String result) {
        return ResponseEntity.status(status).body(BookingResult.failure(code, result));
    }
}
