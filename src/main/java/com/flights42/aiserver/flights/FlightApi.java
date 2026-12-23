package com.flights42.aiserver.flights;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Client for the public demo flight API. */
@Component
public class FlightApi {

    private static final ParameterizedTypeReference<List<Flight>> FLIGHTS = new ParameterizedTypeReference<>() {
    };

    private final RestClient http;

    public FlightApi(RestClient.Builder builder, @Value("${flights42.flight-api-url}") String url) {
        this.http = builder.baseUrl(url).build();
    }

    public List<Flight> find(String from, String to) {
        return http.get().uri("?from={from}&to={to}", from, to).retrieve().body(FLIGHTS).stream()
                .map(f -> new Flight(f.id(), CityAliases.canonical(f.from()), CityAliases.canonical(f.to()), f.date(), f.delay()))
                .toList();
    }

    public Optional<Flight> findById(int id) {
        try {
            return Optional.ofNullable(http.get().uri("{id}", id).retrieve().body(Flight.class));
        }
        catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    public List<Flight> findByIds(Collection<Integer> ids) {
        return ids.parallelStream().map(this::findById).flatMap(Optional::stream).toList();
    }

    /** Tries the known spellings of both cities and optionally filters by day. */
    public List<Flight> search(String from, String to, @Nullable String date) {
        for (var fromCity : CityAliases.candidates(from)) {
            for (var toCity : CityAliases.candidates(to)) {
                var flights = find(fromCity, toCity);
                if (!flights.isEmpty()) {
                    return filterByDay(flights, date);
                }
            }
        }
        return List.of();
    }

    private static List<Flight> filterByDay(List<Flight> flights, @Nullable String date) {
        return date == null || date.isBlank()
                ? flights
                : flights.stream().filter(flight -> date.startsWith(flight.day())).toList();
    }
}
