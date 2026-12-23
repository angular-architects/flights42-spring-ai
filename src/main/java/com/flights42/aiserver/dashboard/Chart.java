package com.flights42.aiserver.dashboard;

import java.util.List;

/** A pie chart only uses the first series. */
record Chart(Type type, String title, List<String> labels, List<Series> series) {

    enum Type { bar, pie }

    record Series(String label, List<Integer> data) {
    }
}
