package com.flights42.aiserver.dashboard;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ChartController {

    private final ChartStore charts;

    ChartController(ChartStore charts) {
        this.charts = charts;
    }

    @GetMapping(path = "/charts/{id}.svg", produces = "image/svg+xml;charset=UTF-8")
    ResponseEntity<String> chart(@PathVariable String id) {
        return ResponseEntity.of(charts.find(id));
    }
}
