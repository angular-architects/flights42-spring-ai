package com.flights42.aiserver.dashboard;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Keeps the rendered charts in memory, so that the dashboard only needs to put
 * a short URL into the A2UI data model.
 */
@Component
class ChartStore {

    private final Map<String, String> svgs = new ConcurrentHashMap<>();

    private final String publicUrl;

    ChartStore(@Value("${flights42.public-url}") String publicUrl) {
        this.publicUrl = publicUrl;
    }

    /** Returns the URL the client loads the chart from. */
    String add(Chart chart) {
        var id = UUID.randomUUID().toString();
        svgs.put(id, ChartSvg.render(chart));
        return publicUrl + "/charts/" + id + ".svg";
    }

    Optional<String> find(String id) {
        return Optional.ofNullable(svgs.get(id));
    }
}
