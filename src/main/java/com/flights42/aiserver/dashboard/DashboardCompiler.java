package com.flights42.aiserver.dashboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.IntStream;

import com.flights42.aiserver.a2ui.A2ui;
import com.flights42.aiserver.a2ui.Ui;
import com.flights42.aiserver.bookings.BookingStore;
import com.flights42.aiserver.dashboard.DashboardTile.BoardingPasses;
import com.flights42.aiserver.dashboard.DashboardTile.BookedFlightsList;
import com.flights42.aiserver.dashboard.DashboardTile.DelayShareChart;
import com.flights42.aiserver.dashboard.DashboardTile.DelayedFlightsTable;
import com.flights42.aiserver.dashboard.DashboardTile.DelaysPerDayChart;
import com.flights42.aiserver.dashboard.DashboardTile.FlightSearch;
import com.flights42.aiserver.dashboard.DashboardTile.FlightsTable;
import com.flights42.aiserver.dashboard.DashboardTile.Hotels;
import com.flights42.aiserver.dashboard.DashboardTile.RentalCars;
import com.flights42.aiserver.dashboard.DashboardTile.Route;
import com.flights42.aiserver.dashboard.DashboardTile.RouteTile;
import com.flights42.aiserver.dashboard.DashboardTile.WeatherList;
import com.flights42.aiserver.flights.Flight;
import com.flights42.aiserver.flights.FlightApi;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Turns the tiles chosen by the model into one A2UI surface. This is plain code:
 * the same tiles always give the same layout, only the data differs.
 *
 * Every tile is a card. Its components get ids like "t2_card" and bind to its
 * part of the data model, e.g. "/t2/flights/0/date".
 */
@Component
class DashboardCompiler {

    /** A data source the compiler used, e.g. a flight search. */
    record DataStep(String name, Map<String, Object> args, Map<String, Object> result) {
    }

    record CompiledDashboard(A2ui.Surface surface, List<DataStep> dataSteps) {
    }

    private static final int DEFAULT_MAX_FLIGHT_ROWS = 30;

    private final FlightApi flightApi;

    private final BookingStore bookings;

    private final ChartStore charts;

    private final String publicUrl;

    DashboardCompiler(FlightApi flightApi, BookingStore bookings, ChartStore charts,
            @Value("${flights42.public-url}") String publicUrl) {
        this.flightApi = flightApi;
        this.bookings = bookings;
        this.charts = charts;
        this.publicUrl = publicUrl;
    }

    CompiledDashboard compile(List<DashboardTile> tiles) {
        var data = loadData(tiles);

        var rootChildren = new ArrayList<String>();
        var components = new ArrayList<Map<String, Object>>();
        var dataModel = new LinkedHashMap<String, Object>();

        for (var i = 0; i < tiles.size(); i++) {
            var t = new TileBuilder(i);
            switch (tiles.get(i)) {
                case FlightsTable tile -> flightsTable(t, tile, tile.maxRows(), false, data);
                case DelayedFlightsTable tile -> flightsTable(t, tile, tile.maxRows(), true, data);
                case DelayShareChart tile -> delayShareChart(t, tile, data);
                case DelaysPerDayChart tile -> delaysPerDayChart(t, tile, data);
                case BoardingPasses tile -> boardingPasses(t, tile, data);
                case BookedFlightsList tile -> bookedFlightsList(t, tile, data);
                case FlightSearch tile -> flightSearch(t, tile);
                case RentalCars tile -> rentalCars(t, tile, data);
                case Hotels tile -> hotels(t, tile, data);
                case WeatherList tile -> weatherList(t, tile, data);
            }

            if (t.rootId != null) {
                rootChildren.add(t.rootId);
            }
            components.addAll(t.components);
            dataModel.put(t.key, t.data);
        }

        components.addFirst(Ui.column("root", rootChildren));
        return new CompiledDashboard(A2ui.createSurface("dash-" + UUID.randomUUID(), components, dataModel), data.steps);
    }

    // ---- Data ----------------------------------------------------------------------

    private record DashboardData(List<Flight> bookedFlights, Map<Route, List<Flight>> flightsByRoute, List<DataStep> steps) {

        String nextDestination() {
            return bookedFlights.isEmpty() ? "Hamburg" : bookedFlights.getFirst().to();
        }

        List<Flight> flightsFor(RouteTile tile) {
            return flightsByRoute.get(tile.route());
        }

        void addStep(String name, Map<String, Object> args, Map<String, Object> result) {
            steps.add(new DataStep(name, args, result));
        }
    }

    /** Loads the flights all tiles need, each route only once. */
    private DashboardData loadData(List<DashboardTile> tiles) {
        var data = new DashboardData(new ArrayList<>(), new LinkedHashMap<>(), new ArrayList<>());

        for (var tile : tiles) {
            if (tile instanceof RouteTile routeTile && !data.flightsByRoute.containsKey(routeTile.route())) {
                var route = routeTile.route();
                var flights = flightApi.search(route.from(), route.to(), null);
                data.flightsByRoute.put(route, flights);
                data.addStep("searchFlights", Map.of("from", route.from(), "to", route.to()), Map.of("count", flights.size()));
            }
        }

        if (tiles.stream().anyMatch(DashboardCompiler::needsBookedFlights)) {
            data.bookedFlights.addAll(flightApi.findByIds(bookings.bookedIds()));
            data.bookedFlights.sort(Comparator.comparing(Flight::date));
            data.addStep("findBookedFlights", Map.of(), Map.of("count", data.bookedFlights.size()));
        }
        return data;
    }

    private static boolean needsBookedFlights(DashboardTile tile) {
        return switch (tile) {
            case BoardingPasses _, BookedFlightsList _, WeatherList _ -> true;
            case RentalCars cars -> cars.city() == null;
            case Hotels hotels -> hotels.city() == null;
            case RouteTile _, FlightSearch _ -> false;
        };
    }

    // ---- Tiles ---------------------------------------------------------------------

    private static void flightsTable(TileBuilder t, RouteTile tile, @Nullable Integer maxRows, boolean onlyDelayed, DashboardData data) {
        var title = "## %s %s → %s".formatted(onlyDelayed ? "Delayed flights" : "Flights", tile.from(), tile.to());
        var flights = data.flightsFor(tile).stream()
                .filter(flight -> !onlyDelayed || flight.delay() > 0)
                .limit(or(maxRows, DEFAULT_MAX_FLIGHT_ROWS))
                .toList();

        if (flights.isEmpty()) {
            t.emptyCard(title, onlyDelayed ? "No delayed flights for this route." : "No flights found for this route.");
            return;
        }

        var rowIds = new ArrayList<>(List.of(t.id("hdr")));
        rowIds.addAll(t.ids("r", flights.size()));
        t.card(title, rowIds);

        t.tableRow(t.id("hdr"), List.of("**Flight**", "**Date**", "**Time**", onlyDelayed ? "**Delay (min)**" : "**Status**"));
        for (var row = 0; row < flights.size(); row++) {
            var path = "flights/" + row;
            t.tableRow(t.id("r" + row), List.of(
                    t.bind(path + "/number"), t.bind(path + "/date"), t.bind(path + "/time"), t.bind(path + "/status")));
        }

        t.data = Map.of("flights", flights.stream()
                .map(flight -> Map.of(
                        "number", "" + flight.id(),
                        "date", flight.day(),
                        "time", flight.date().substring(11, 16),
                        "status", onlyDelayed ? "" + flight.delay() : status(flight)))
                .toList());
    }

    private void delayShareChart(TileBuilder t, DelayShareChart tile, DashboardData data) {
        var flights = data.flightsFor(tile);
        var delayed = countDelayed(flights);
        var onTime = flights.size() - delayed;
        var type = or(tile.chartType(), Chart.Type.pie);

        var url = charts.add(new Chart(type,
                "On-time vs. delayed (%s → %s)".formatted(tile.from(), tile.to()),
                List.of("On time", "Delayed"),
                List.of(new Chart.Series("Flights", List.of(onTime, delayed)))));

        data.addStep("renderFlightChart",
                Map.of("from", tile.from(), "to", tile.to(), "type", "delayShare", "chartType", type),
                Map.of("onTime", onTime, "delayed", delayed, "total", flights.size(), "url", url));

        t.chartCard("## Delay share %s → %s".formatted(tile.from(), tile.to()), url);
    }

    private void delaysPerDayChart(TileBuilder t, DelaysPerDayChart tile, DashboardData data) {
        var days = new TreeMap<String, List<Flight>>();
        data.flightsFor(tile).forEach(flight -> days.computeIfAbsent(flight.day(), _ -> new ArrayList<>()).add(flight));

        var url = charts.add(new Chart(Chart.Type.bar,
                "Delays per day (%s → %s)".formatted(tile.from(), tile.to()),
                List.copyOf(days.keySet()),
                List.of(
                        new Chart.Series("On time", days.values().stream().map(day -> day.size() - countDelayed(day)).toList()),
                        new Chart.Series("Delayed", days.values().stream().map(DashboardCompiler::countDelayed).toList()))));

        data.addStep("renderFlightChart",
                Map.of("from", tile.from(), "to", tile.to(), "type", "delaysPerDay", "chartType", "bar"),
                Map.of("days", days.size(), "url", url));

        t.chartCard("## Delays per day %s → %s".formatted(tile.from(), tile.to()), url);
    }

    /** Boarding passes are shown without a card around them. */
    private static void boardingPasses(TileBuilder t, BoardingPasses tile, DashboardData data) {
        var flights = data.bookedFlights.stream().limit(or(tile.count(), 2)).toList();
        if (flights.isEmpty()) {
            return;
        }

        var ticketIds = t.ids("t", flights.size());
        t.rootId = t.id("stack");
        t.components.add(Ui.column(t.rootId, ticketIds));
        for (var i = 0; i < flights.size(); i++) {
            t.components.add(Ui.ticketWidget(ticketIds.get(i), t.bind("tickets/" + i)));
        }

        t.data = Map.of("tickets", flights.stream()
                .map(flight -> Map.of("id", flight.id(), "from", flight.from(), "to", flight.to(), "date", flight.day(), "delay", flight.delay()))
                .toList());
    }

    private static void bookedFlightsList(TileBuilder t, BookedFlightsList tile, DashboardData data) {
        var title = "## My booked flights";
        var showCheckIn = or(tile.showCheckInButton(), true);
        var showWeather = or(tile.showWeather(), true);
        var flights = data.bookedFlights.stream().limit(or(tile.maxRows(), Integer.MAX_VALUE)).toList();

        if (flights.isEmpty()) {
            t.emptyCard(title, "You have no booked flights.");
            return;
        }

        var rowIds = t.ids("r", flights.size());
        t.card(title, rowIds);

        for (var i = 0; i < flights.size(); i++) {
            var id = rowIds.get(i);
            var path = "flights/" + i;

            var lines = new ArrayList<>(List.of(id + "_title", id + "_meta"));
            if (showCheckIn) {
                lines.add(id + "_btn");
            }

            t.components.add(Ui.row(id, "start", List.of(id + "_col")));
            t.components.add(Ui.weighted(3, Ui.column(id + "_col", lines)));
            t.components.add(Ui.text(id + "_title", t.bind(path + "/route")));
            t.components.add(Ui.bodyText(id + "_meta", t.bind(path + "/meta")));

            if (showCheckIn) {
                var checkIn = Ui.callFunction("checkIn", Map.of("flightId", t.bind(path + "/id")));
                t.components.add(Ui.button(id + "_btn", id + "_btn_label", checkIn));
                t.components.add(Ui.text(id + "_btn_label", "Check in"));
            }
        }

        t.data = Map.of("flights", flights.stream()
                .map(flight -> Map.of(
                        "id", flight.id(),
                        "route", "### %s → %s".formatted(flight.from(), flight.to()),
                        "meta", showWeather
                                ? "%s · %s · %s".formatted(flight.day(), weatherText(flight, data), status(flight))
                                : "%s · %s".formatted(flight.day(), status(flight))))
                .toList());
    }

    private static void flightSearch(TileBuilder t, FlightSearch tile) {
        var from = t.bind("search/from");
        var to = t.bind("search/to");

        t.card("## Find a flight", List.of(t.id("from"), t.id("to"), t.id("btn")));
        t.components.add(Ui.textField(t.id("from"), "From", from));
        t.components.add(Ui.textField(t.id("to"), "To", to));
        t.components.add(Ui.button(t.id("btn"), t.id("btn_label"),
                Ui.sendEvent("dashboardFlightSearch", "Search flights", Map.of("from", from, "to", to))));
        t.components.add(Ui.text(t.id("btn_label"), "Search"));

        t.data = Map.of("search", Map.of("from", or(tile.defaultFrom(), "Graz"), "to", or(tile.defaultTo(), "Hamburg")));
    }

    private void rentalCars(TileBuilder t, RentalCars tile, DashboardData data) {
        var city = or(tile.city(), data.nextDestination());
        var cars = TravelExtras.searchRentalCars(city).stream().limit(or(tile.maxItems(), Integer.MAX_VALUE)).toList();
        data.addStep("searchRentalCars", Map.of("city", city), Map.of("count", cars.size()));

        t.imageList("## Rent a car in " + city, cars.stream()
                .map(car -> imageItem(car.imagePath(), "%s — %s".formatted(car.category(), car.model()),
                        "From %d EUR / day".formatted(car.pricePerDay())))
                .toList());
    }

    private void hotels(TileBuilder t, Hotels tile, DashboardData data) {
        var city = or(tile.city(), data.nextDestination());
        var hotels = TravelExtras.searchHotels(city).stream().limit(or(tile.maxItems(), Integer.MAX_VALUE)).toList();
        data.addStep("searchHotels", Map.of("city", city), Map.of("count", hotels.size()));

        t.imageList("## Hotels in " + city, hotels.stream()
                .map(hotel -> imageItem(hotel.imagePath(), hotel.name(),
                        "%d★ — from %d EUR / night".formatted(hotel.stars(), hotel.pricePerNight())))
                .toList());
    }

    /** The images are served by this server, so the client needs absolute URLs. */
    private Map<String, Object> imageItem(String imagePath, String title, String subtitle) {
        return Map.of("image", publicUrl + imagePath, "title", "### " + title, "subtitle", subtitle);
    }

    private static void weatherList(TileBuilder t, WeatherList tile, DashboardData data) {
        var title = "## Weather at your destinations";
        var flights = data.bookedFlights.stream().limit(or(tile.maxRows(), Integer.MAX_VALUE)).toList();

        if (flights.isEmpty()) {
            t.emptyCard(title, "No upcoming destinations.");
            return;
        }

        var lineIds = t.ids("w", flights.size());
        t.card(title, lineIds);
        for (var i = 0; i < flights.size(); i++) {
            t.components.add(Ui.bodyText(lineIds.get(i), t.bind("items/" + i + "/text")));
        }

        t.data = Map.of("items", flights.stream()
                .map(flight -> Map.of("text", "%s · %s · %s".formatted(flight.to(), flight.day(), weatherText(flight, data))))
                .toList());
    }

    // ---- Helpers -------------------------------------------------------------------

    /** E.g. "☀️ Sunny — 21 °C" */
    private static String weatherText(Flight flight, DashboardData data) {
        var weather = TravelExtras.forecast(flight.to(), flight.day());
        data.addStep("weatherForecast",
                Map.of("city", flight.to(), "date", flight.day()),
                Map.of("condition", weather.condition(), "temperatureC", weather.temperatureC()));

        return "%s %s — %d °C".formatted(weather.icon(), weather.condition(), weather.temperatureC());
    }

    private static String status(Flight flight) {
        return flight.delay() > 0 ? "Delayed by " + flight.delay() + " min" : "On time";
    }

    private static int countDelayed(List<Flight> flights) {
        return (int) flights.stream().filter(flight -> flight.delay() > 0).count();
    }

    private static <T> T or(@Nullable T value, T defaultValue) {
        return value == null ? defaultValue : value;
    }

    /** Collects the components of the tile at the given position and its part of the data model. */
    private static class TileBuilder {

        final String key;

        final List<Map<String, Object>> components = new ArrayList<>();

        Map<String, Object> data = Map.of();

        /** The component that goes into the dashboard's root column. */
        @Nullable String rootId;

        TileBuilder(int index) {
            key = "t" + index;
        }

        String id(String name) {
            return key + "_" + name;
        }

        List<String> ids(String prefix, int count) {
            return IntStream.range(0, count).mapToObj(i -> id(prefix + i)).toList();
        }

        Map<String, Object> bind(String path) {
            return Ui.bind("/" + key + "/" + path);
        }

        void card(String title, List<String> contentIds) {
            var children = new ArrayList<>(List.of(id("title")));
            children.addAll(contentIds);

            rootId = id("card");
            components.add(Ui.card(rootId, id("body")));
            components.add(Ui.column(id("body"), children));
            components.add(Ui.text(id("title"), title));
        }

        void emptyCard(String title, String message) {
            card(title, List.of(id("body_empty")));
            components.add(Ui.bodyText(id("body_empty"), message));
        }

        void chartCard(String title, String url) {
            card(title, List.of(id("img")));
            components.add(Ui.image(id("img"), bind("chart")));
            data = Map.of("chart", url);
        }

        void tableRow(String rowId, List<?> cells) {
            components.add(Ui.row(rowId, "stretch", IntStream.range(0, cells.size()).mapToObj(c -> rowId + "_c" + c).toList()));
            for (var c = 0; c < cells.size(); c++) {
                components.add(Ui.weighted(1, Ui.text(rowId + "_c" + c, cells.get(c))));
            }
        }

        void imageList(String title, List<Map<String, Object>> items) {
            var rowIds = ids("r", items.size());
            card(title, rowIds);
            for (var i = 0; i < items.size(); i++) {
                var id = rowIds.get(i);
                components.add(Ui.row(id, "start", List.of(id + "_img", id + "_col")));
                components.add(Ui.weighted(1, Ui.image(id + "_img", bind("items/" + i + "/image"))));
                components.add(Ui.weighted(3, Ui.column(id + "_col", List.of(id + "_title", id + "_sub"))));
                components.add(Ui.text(id + "_title", bind("items/" + i + "/title")));
                components.add(Ui.bodyText(id + "_sub", bind("items/" + i + "/subtitle")));
            }
            data = Map.of("items", items);
        }
    }
}
