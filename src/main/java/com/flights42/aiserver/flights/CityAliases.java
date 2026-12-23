package com.flights42.aiserver.flights;

import java.util.LinkedHashSet;
import java.util.List;

/**
 * The demo flight API stores city names inconsistently (e.g. "Rome" but "Wien")
 * and only finds exact spellings. The hotel data echoes whatever name it gets.
 * To keep flights and hotels of the same city consistent, known spellings are
 * treated as one city with one canonical name: the one the flight API uses.
 */
public final class CityAliases {

    private static final List<List<String>> GROUPS = List.of(
            List.of("Wien", "Vienna"),
            List.of("Rome", "Rom"),
            List.of("Munich", "München", "Muenchen"),
            List.of("Prague", "Prag"),
            List.of("Cologne", "Köln", "Koeln"),
            List.of("Florence", "Florenz"),
            List.of("Venice", "Venedig"),
            List.of("Milan", "Mailand"),
            List.of("Naples", "Neapel"),
            List.of("Geneva", "Genf"),
            List.of("Lisbon", "Lissabon"),
            List.of("Warsaw", "Warschau"),
            List.of("Copenhagen", "Kopenhagen"),
            List.of("Athens", "Athen"),
            List.of("Brussels", "Brüssel", "Bruessel"));

    private CityAliases() {
    }

    public static String canonical(String city) {
        var group = findGroup(city.strip());
        return group.isEmpty() ? city.strip() : group.getFirst();
    }

    /** The caller's spelling first, then the canonical one, then the rest. */
    public static Iterable<String> candidates(String city) {
        var candidates = new LinkedHashSet<String>();
        candidates.add(city.strip());
        candidates.addAll(findGroup(city.strip()));
        return candidates;
    }

    private static List<String> findGroup(String city) {
        return GROUPS.stream()
                .filter(group -> group.stream().anyMatch(city::equalsIgnoreCase))
                .findFirst()
                .orElse(List.of());
    }
}
