package com.flights42.aiserver.reporting;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.flights42.aiserver.flights.FlightApi;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.proxy.ProxyExecutable;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Lets the model aggregate flight data with a JavaScript snippet. The snippet
 * runs in a GraalJS sandbox: it can only use the two host functions we expose
 * and is stopped after 30 seconds.
 */
@Component
public class JavaScriptTools {

    public record ChartItem(String name, double value) {
    }

    public record ChartData(List<ChartItem> data, String code, String title) {
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private static final JsonMapper JSON = JsonMapper.shared();

    private final FlightApi flightApi;

    private final Duration timeout;

    @Autowired
    public JavaScriptTools(FlightApi flightApi) {
        this(flightApi, TIMEOUT);
    }

    JavaScriptTools(FlightApi flightApi, Duration timeout) {
        this.flightApi = flightApi;
        this.timeout = timeout;
    }

    @Tool(description = """
            Runs a snippet of JavaScript inside a GraalJS sandbox to aggregate flight data into
            chart-ready { name, value } pairs.

            The snippet is executed AS AN ES MODULE, so top-level await is supported. There is NO
            wrapping function: write straight-line statements; do NOT use return.

            TWO host functions are exposed:

              await loadFlights(from: string, to: string): Promise<Flight[]>
              submitResult(items: { name: string, value: number }[]): void

            where from/to are city names with the first letter uppercase (e.g. "Graz", "Hamburg")
            and each Flight has the shape { id: number, from: string, to: string, date: string,
            delay: number } (date is ISO, delay is minutes).

            Workflow inside the snippet:
              1. Call await loadFlights(from, to) once for every connection the request needs.
              2. Aggregate the loaded arrays into the chart-ready { name, value }[] shape.
              3. Call submitResult(items) EXACTLY ONCE with that array.

            The sandbox has NO other host APIs: no fetch, no import, no require, no console.
            It is stopped after 30 s.

            The tool returns { data, code, title }; forward data and title to the client renderChart tool.
            """)
    public ChartData executeJavaScript(
            @ToolParam(description = "Module body. Use await loadFlights(from, to), aggregate into { name, value }[], then call submitResult(items) exactly once.") String code,
            @ToolParam(description = "Human-readable chart title.") String title) {
        var result = new AtomicReference<List<ChartItem>>();

        try (var sandbox = createSandbox()) {
            // Exchange data as plain JSON, so the snippet sees ordinary JavaScript objects.
            var json = sandbox.eval("js", "JSON");
            var globals = sandbox.getBindings("js");

            globals.putMember("loadFlights", (ProxyExecutable) args -> {
                var flights = flightApi.search(args[0].asString(), args[1].asString(), null);
                return json.invokeMember("parse", JSON.writeValueAsString(flights));
            });

            globals.putMember("submitResult", (ProxyExecutable) args -> {
                var items = json.invokeMember("stringify", args[0]).asString();
                result.set(JSON.readValue(items, new TypeReference<>() { }));
                return null;
            });

            runWithTimeout(sandbox, code);
        }

        if (result.get() == null) {
            throw new IllegalStateException("The snippet did not call submitResult(items).");
        }
        return new ChartData(result.get(), code, title);
    }

    private static Context createSandbox() {
        return Context.newBuilder("js") // no access to Java, files, network, threads
                .option("engine.WarnInterpreterOnly", "false")
                .option("js.unhandled-rejections", "throw") // errors after an await
                .option("js.console", "false")
                .option("js.print", "false")
                .option("js.load", "false")
                .build();
    }

    private void runWithTimeout(Context sandbox, String code) {
        var stop = CompletableFuture.runAsync(() -> sandbox.close(true),
                CompletableFuture.delayedExecutor(timeout.toMillis(), TimeUnit.MILLISECONDS));
        try {
            sandbox.eval(Source.newBuilder("js", code, "snippet.mjs").mimeType("application/javascript+module").build());
        }
        catch (PolyglotException e) {
            throw e.isCancelled()
                    ? new IllegalStateException("The snippet was stopped after " + timeout.toSeconds() + " s.")
                    : new IllegalStateException(e.getMessage());
        }
        catch (IOException e) {
            throw new IllegalStateException(e);
        }
        finally {
            stop.cancel(false);
        }
    }
}
