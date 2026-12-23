package com.flights42.aiserver.a2ui;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Helpers for building A2UI 1.0 components in code (see DashboardCompiler).
 * Components are flat and reference their children by id.
 */
public final class Ui {

    private Ui() {
    }

    public static Map<String, Object> card(String id, String child) {
        return component(id, "Card", "child", child);
    }

    public static Map<String, Object> column(String id, List<String> children) {
        return component(id, "Column", "children", children);
    }

    public static Map<String, Object> row(String id, String align, List<String> children) {
        return component(id, "Row", "align", align, "children", children);
    }

    public static Map<String, Object> text(String id, Object text) {
        return component(id, "Text", "text", text);
    }

    public static Map<String, Object> bodyText(String id, Object text) {
        return component(id, "Text", "text", text, "variant", "body");
    }

    public static Map<String, Object> image(String id, Object url) {
        return component(id, "Image", "url", url);
    }

    public static Map<String, Object> textField(String id, String label, Object value) {
        return component(id, "TextField", "label", label, "value", value);
    }

    public static Map<String, Object> button(String id, String child, Object action) {
        return component(id, "Button", "child", child, "action", action);
    }

    public static Map<String, Object> ticketWidget(String id, Object ticket) {
        return component(id, "TicketWidget", "ticket", ticket);
    }

    /** The relative width of a component within its row, like CSS flex-grow. */
    public static Map<String, Object> weighted(int weight, Map<String, Object> component) {
        component.put("weight", weight);
        return component;
    }

    /** A value the client reads from the data model, e.g. bind("/t0/flights/0/date"). */
    public static Map<String, Object> bind(String path) {
        return Map.of("@path", path);
    }

    /** A button action that calls a function of the client's catalog. */
    public static Map<String, Object> callFunction(String name, Map<String, Object> args) {
        return Map.of("functionCall", Map.of("@call", name, "args", args));
    }

    /** A button action that sends an event (and a user message) to the agent. */
    public static Map<String, Object> sendEvent(String name, String userMessage, Map<String, Object> context) {
        return Map.of("event", Map.of("name", name, "userMessage", userMessage, "context", context));
    }

    private static Map<String, Object> component(String id, String type, Object... properties) {
        var component = new LinkedHashMap<String, Object>();
        component.put("id", id);
        component.put("component", type);
        for (var i = 0; i < properties.length; i += 2) {
            component.put((String) properties[i], properties[i + 1]);
        }
        return component;
    }
}
