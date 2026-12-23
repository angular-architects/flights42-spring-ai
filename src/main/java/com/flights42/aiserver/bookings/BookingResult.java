package com.flights42.aiserver.bookings;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.flights42.aiserver.flights.Flight;

import org.jspecify.annotations.Nullable;

/**
 * Result of booking or cancelling a flight. The Angular action cards and the
 * /bookings endpoints both expect this shape: { ok, result, flight?, code? }.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record BookingResult(
        boolean ok,
        String result,
        @Nullable Flight flight,
        @Nullable String code,
        @Nullable String paymentMethod) {

    public static BookingResult success(String result, Flight flight) {
        return new BookingResult(true, result, flight, null, null);
    }

    public static BookingResult failure(String code, String result) {
        return new BookingResult(false, result, null, code, null);
    }
}
