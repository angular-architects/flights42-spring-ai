package com.flights42.aiserver.travelplanner;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.flights42.aiserver.flights.CityAliases;
import com.flights42.aiserver.flights.Flight;
import com.flights42.aiserver.flights.FlightApi;
import com.flights42.aiserver.hotels.Hotel;
import com.flights42.aiserver.hotels.HotelTools;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * Takes a rough plan, loads flights and hotels for it deterministically, then
 * lets an agent pick the concrete flights and hotels:
 *
 * <pre>findFlights -> findHotels -> finalize</pre>
 */
@Component
public class PackageTourWorkflow {

    /** Informs the caller about the progress of a running workflow. */
    public interface Progress {

        void stepStarted(String step);

        void stepFinished(String step);

        void serviceCalled(String step, String tool, Object args, Object result);
    }

    record LegOptions(String from, String to, String date, List<Flight> candidates) {
    }

    record CityOptions(String city, List<Hotel> hotels) {
    }

    private final FlightApi flightApi;

    private final ChatClient planFinalizer;

    public PackageTourWorkflow(FlightApi flightApi, @Qualifier("planFinalizerAgent") ChatClient planFinalizer) {
        this.flightApi = flightApi;
        this.planFinalizer = planFinalizer;
    }

    public TravelPlan run(RoughPlan plan, Progress progress) {
        var legs = step("findFlights", progress, () -> findFlights(plan, progress));
        var cities = step("findHotels", progress, () -> findHotels(legs, progress));
        return step("finalize", progress, () -> finalizePlan(plan, legs, cities));
    }

    private static <T> T step(String name, Progress progress, Supplier<T> action) {
        progress.stepStarted(name);
        var result = action.get();
        progress.stepFinished(name);
        return result;
    }

    /** Loads flight candidates for every leg of the rough plan, restricted to the planned day. */
    private List<LegOptions> findFlights(RoughPlan plan, Progress progress) {
        var legs = new ArrayList<LegOptions>();
        for (var leg : plan.flights()) {
            var candidates = flightApi.search(leg.from(), leg.to(), leg.date());
            progress.serviceCalled("findFlights", "searchFlights", leg, candidates);
            legs.add(new LegOptions(leg.from(), leg.to(), leg.date(), candidates));
        }
        return legs;
    }

    /** Loads hotel options for every city the traveller stays in overnight (no agent needed). */
    private List<CityOptions> findHotels(List<LegOptions> legs, Progress progress) {
        var cities = new ArrayList<CityOptions>();
        for (var city : overnightCities(legs)) {
            var options = new CityOptions(city, HotelTools.findHotelsForCity(city));
            progress.serviceCalled("findHotels", "findHotels", Map.of("city", city), options);
            cities.add(options);
        }
        return cities;
    }

    /** A city is an overnight city when the next leg leaves on a later day than we arrived. */
    private static Iterable<String> overnightCities(List<LegOptions> legs) {
        var cities = new LinkedHashSet<String>();
        for (var i = 0; i + 1 < legs.size(); i++) {
            if (legs.get(i + 1).date().compareTo(legs.get(i).date()) > 0) {
                cities.add(CityAliases.canonical(legs.get(i).to()));
            }
        }
        return cities;
    }

    /** Lets an agent pick one flight per leg and one hotel per city. */
    private TravelPlan finalizePlan(RoughPlan plan, List<LegOptions> legs, List<CityOptions> cities) {
        var prompt = """
                Original user request: %s

                Available flights per leg (in travel order):
                %s

                Available hotels per city:
                %s
                """.formatted(plan.userPrompt(), json(legs), json(cities));

        var chosen = planFinalizer.prompt().user(prompt).call().entity(TravelPlan.class);
        return onlyLoadedOptions(chosen, legs, cities);
    }

    /**
     * Never trust the model blindly: keep only flights and hotels we actually
     * loaded and fall back to the first option where it picked nothing valid.
     */
    static TravelPlan onlyLoadedOptions(TravelPlan chosen, List<LegOptions> legs, List<CityOptions> cities) {
        var flights = legs.stream()
                .map(LegOptions::candidates)
                .filter(candidates -> !candidates.isEmpty())
                .map(candidates -> candidates.stream()
                        .filter(flight -> chosen.flights().stream().anyMatch(c -> c.id() == flight.id()))
                        .findFirst()
                        .orElse(candidates.getFirst()))
                .toList();

        var hotels = cities.stream()
                .map(options -> options.hotels().stream()
                        .filter(hotel -> chosen.hotels().stream()
                                .anyMatch(c -> c.city().equals(hotel.city()) && c.id().equals(hotel.id())))
                        .findFirst()
                        .orElse(options.hotels().getFirst()))
                .toList();

        return new TravelPlan(chosen.summary(), flights, hotels);
    }

    private static String json(Object value) {
        return JsonMapper.shared().writerWithDefaultPrettyPrinter().writeValueAsString(value);
    }
}
