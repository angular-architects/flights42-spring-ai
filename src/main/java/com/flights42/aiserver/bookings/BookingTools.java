package com.flights42.aiserver.bookings;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.flights42.aiserver.agui.RunContext;
import com.flights42.aiserver.agui.SuspendOption;
import com.flights42.aiserver.agui.ToolSuspendedException;
import com.flights42.aiserver.flights.Flight;
import com.flights42.aiserver.flights.FlightApi;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import static com.flights42.aiserver.bookings.BookingResult.failure;

/**
 * Human in the loop: both tools first check whether the request makes sense and
 * then suspend to ask the user. They run a second time with the user's answer.
 */
@Component
public class BookingTools {

    /** Payloads of the buttons the client shows for a suspended tool call. */
    record PaymentSelection(String selection) {
    }

    record Approval(boolean approved) {
    }

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH).withZone(ZoneOffset.UTC);

    private final BookingStore store;

    private final FlightApi flightApi;

    public BookingTools(BookingStore store, FlightApi flightApi) {
        this.store = store;
        this.flightApi = flightApi;
    }

    @Tool(name = "bookFlightTool", description = """
            Books a flight for the current passenger. Requires the user to choose a payment method
            (credit card or bonus miles) once pre-checks pass; the user may also cancel.
            Fails if the flight does not exist or is already booked.
            """)
    public BookingResult bookFlight(
            @ToolParam(description = "The id of the flight to book.") int flightId, ToolContext toolContext) {
        var answer = RunContext.from(toolContext).resumeData(PaymentSelection.class).map(PaymentSelection::selection);

        if (answer.filter("cancel"::equals).isPresent()) {
            return failure("USER_CANCELLED", "Booking of flight " + flightId + " was cancelled by the user.");
        }
        if (store.isBooked(flightId)) {
            return failure("ALREADY_BOOKED", "Flight " + flightId + " is already booked.");
        }

        var found = flightApi.findById(flightId);
        if (found.isEmpty()) {
            return failure("NOT_FOUND", "Flight " + flightId + " does not exist.");
        }

        var flight = found.get();
        var selection = answer.orElseThrow(() -> new ToolSuspendedException(
                "How would you like to pay for flight " + describe(flight) + "?",
                new SuspendOption("Pay with credit card", new PaymentSelection("creditCard")),
                new SuspendOption("Pay with bonus miles", new PaymentSelection("miles")),
                new SuspendOption("Cancel", new PaymentSelection("cancel"))));

        store.add(flightId);

        var paidWith = selection.equals("miles") ? "bonus miles" : "credit card";
        return new BookingResult(true, "Booked flight " + describe(flight) + " (paid with " + paidWith + ").",
                flight, null, selection);
    }

    @Tool(name = "cancelFlightTool", description = """
            Cancels a previously booked flight for the current passenger.
            Requires explicit user approval once pre-checks pass. Fails if the flight is not booked.
            """)
    public BookingResult cancelFlight(
            @ToolParam(description = "The id of the flight to cancel.") int flightId, ToolContext toolContext) {
        var answer = RunContext.from(toolContext).resumeData(Approval.class);

        if (answer.isPresent() && !answer.get().approved()) {
            return failure("USER_CANCELLED", "Cancellation of flight " + flightId + " was cancelled by the user.");
        }
        if (!store.isBooked(flightId)) {
            return failure("NOT_BOOKED", "Flight " + flightId + " is not booked.");
        }

        var flight = flightApi.findById(flightId);
        if (answer.isEmpty()) {
            throw new ToolSuspendedException(
                    "Cancel flight " + flight.map(BookingTools::describe).orElse("" + flightId) + "?",
                    new SuspendOption("Accept", new Approval(true)),
                    new SuspendOption("Decline", new Approval(false)));
        }

        store.remove(flightId);

        return flight
                .map(f -> BookingResult.success("Cancelled flight " + describe(f) + ".", f))
                .orElseGet(() -> failure("NOT_FOUND", "Flight " + flightId + " could not be loaded after cancellation."));
    }

    /** E.g. "516 from Graz to Paris on 31 Dec 2026, 15:40" (UTC). */
    private static String describe(Flight flight) {
        return "%d from %s to %s on %s".formatted(
                flight.id(), flight.from(), flight.to(), DATE_FORMAT.format(Instant.parse(flight.date())));
    }
}
