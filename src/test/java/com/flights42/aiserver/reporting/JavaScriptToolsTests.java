package com.flights42.aiserver.reporting;

import java.time.Duration;
import java.util.List;

import com.flights42.aiserver.flights.Flight;
import com.flights42.aiserver.flights.FlightApi;
import com.flights42.aiserver.reporting.JavaScriptTools.ChartItem;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JavaScriptToolsTests {

    private final FlightApi flightApi = mock();

    private final JavaScriptTools tools = new JavaScriptTools(flightApi, Duration.ofSeconds(1));

    @Test
    void aggregatesFlights() {
        when(flightApi.search(any(), any(), any())).thenReturn(List.of(
                new Flight(1, "Graz", "Hamburg", "2026-06-24T08:20:00.000Z", 10),
                new Flight(2, "Graz", "Hamburg", "2026-06-24T08:20:00.000Z", 20)));

        var chart = tools.executeJavaScript("""
                const flights = await loadFlights('Graz', 'Hamburg');
                const sum = flights.reduce((total, f) => total + f.delay, 0);
                submitResult([{ name: 'Average', value: sum / flights.length }]);
                """, "Delays");

        assertThat(chart.data()).containsExactly(new ChartItem("Average", 15));
    }

    @Test
    void stopsEndlessLoops() {
        assertThatThrownBy(() -> run("while (true) {}")).hasMessageContaining("stopped after 1 s");
    }

    @Test
    void reportsErrorsToTheModel() {
        assertThatThrownBy(() -> run("await loadFlights('A', 'B'); oops();")).hasMessageContaining("oops is not defined");
        assertThatThrownBy(() -> run("const x = 1;")).hasMessageContaining("did not call submitResult");
    }

    @Test
    void hidesTheHost() {
        assertThat(run("submitResult([typeof Java, typeof fetch, typeof require, typeof console, typeof load, typeof print]"
                + ".filter(type => type !== 'undefined').map(name => ({ name, value: 1 })))").data()).isEmpty();
        assertThatThrownBy(() -> run("import fs from 'fs';")).isInstanceOf(IllegalStateException.class);
    }

    private JavaScriptTools.ChartData run(String code) {
        return tools.executeJavaScript(code, "Test");
    }
}
