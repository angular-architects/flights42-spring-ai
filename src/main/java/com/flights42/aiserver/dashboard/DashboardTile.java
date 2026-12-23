package com.flights42.aiserver.dashboard;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * The compact dashboard spec the model produces is a list of tiles. The server
 * turns it into an A2UI surface (see DashboardCompiler), so the model never
 * writes A2UI itself.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = DashboardTile.FlightsTable.class, name = "flightsTable"),
        @JsonSubTypes.Type(value = DashboardTile.DelayedFlightsTable.class, name = "delayedFlightsTable"),
        @JsonSubTypes.Type(value = DashboardTile.DelayShareChart.class, name = "delayShareChart"),
        @JsonSubTypes.Type(value = DashboardTile.DelaysPerDayChart.class, name = "delaysPerDayChart"),
        @JsonSubTypes.Type(value = DashboardTile.BoardingPasses.class, name = "boardingPasses"),
        @JsonSubTypes.Type(value = DashboardTile.BookedFlightsList.class, name = "bookedFlightsList"),
        @JsonSubTypes.Type(value = DashboardTile.FlightSearch.class, name = "flightSearch"),
        @JsonSubTypes.Type(value = DashboardTile.RentalCars.class, name = "rentalCars"),
        @JsonSubTypes.Type(value = DashboardTile.Hotels.class, name = "hotels"),
        @JsonSubTypes.Type(value = DashboardTile.WeatherList.class, name = "weatherList")
})
public sealed interface DashboardTile {

    /** A connection, e.g. from "Graz" to "Hamburg". */
    record Route(String from, String to) {
    }

    /**
     * A tile that shows the flights of one route. Its records also implement
     * DashboardTile directly: otherwise their "type" is missing in the JSON schema
     * for the model.
     */
    sealed interface RouteTile extends DashboardTile {

        String from();

        String to();

        default Route route() {
            return new Route(from(), to());
        }
    }

    record FlightsTable(
            String from,
            String to,
            @ToolParam(required = false, description = "Maximum number of flight rows to display. Defaults to 30.") @Nullable Integer maxRows)
            implements DashboardTile, RouteTile {
    }

    record DelayedFlightsTable(
            String from,
            String to,
            @ToolParam(required = false, description = "Maximum number of flight rows to display. Defaults to 30.") @Nullable Integer maxRows)
            implements DashboardTile, RouteTile {
    }

    record DelayShareChart(
            String from,
            String to,
            @ToolParam(required = false, description = "Defaults to \"pie\".") Chart.@Nullable Type chartType)
            implements DashboardTile, RouteTile {
    }

    record DelaysPerDayChart(String from, String to) implements DashboardTile, RouteTile {
    }

    record BoardingPasses(
            @ToolParam(required = false, description = "Number of upcoming booked flights to show (at most 8). Defaults to 2.") @Nullable Integer count)
            implements DashboardTile {
    }

    record BookedFlightsList(
            @ToolParam(required = false, description = "Whether to render a \"Check in\" button per booked flight. Defaults to true.") @Nullable Boolean showCheckInButton,
            @ToolParam(required = false, description = "Whether to enrich each flight entry with a weather forecast for the destination. Defaults to true.") @Nullable Boolean showWeather,
            @ToolParam(required = false, description = "Maximum number of booked flights to list. Defaults to no limit.") @Nullable Integer maxRows)
            implements DashboardTile {
    }

    record FlightSearch(
            @ToolParam(required = false, description = "Defaults to \"Graz\".") @Nullable String defaultFrom,
            @ToolParam(required = false, description = "Defaults to \"Hamburg\".") @Nullable String defaultTo)
            implements DashboardTile {
    }

    record RentalCars(
            @ToolParam(required = false, description = "Defaults to the destination of the next booked flight, otherwise \"Hamburg\".") @Nullable String city,
            @ToolParam(required = false, description = "Maximum number of cars to list. Defaults to no limit.") @Nullable Integer maxItems)
            implements DashboardTile {
    }

    record Hotels(
            @ToolParam(required = false, description = "Defaults to the destination of the next booked flight, otherwise \"Hamburg\".") @Nullable String city,
            @ToolParam(required = false, description = "Maximum number of hotels to list. Defaults to no limit.") @Nullable Integer maxItems)
            implements DashboardTile {
    }

    record WeatherList(
            @ToolParam(required = false, description = "Maximum number of destination forecasts to list. Defaults to no limit.") @Nullable Integer maxRows)
            implements DashboardTile {
    }
}
