package com.flights42.aiserver.a2ui;

import java.util.List;
import java.util.Map;

import com.agui.community.core.event.ActivitySnapshotEvent;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import org.jspecify.annotations.Nullable;

/**
 * Generative UI with A2UI 1.0: a user interface is described as JSON and the
 * client renders it with the components of its catalog.
 */
public final class A2ui {

    public static final String CATALOG_ID = "https://example.com/catalogs/flights42";

    /** One A2UI message. We only need the one that creates a complete surface. */
    public record Operation(String version, CreateSurface createSurface) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CreateSurface(
            String surfaceId, String catalogId,
            List<Map<String, Object>> components, @Nullable Map<String, Object> dataModel) {
    }

    /** The content of an "a2ui-surface" activity and the result of render_a2ui. */
    public record Surface(String surfaceId, @JsonProperty("a2ui_operations") List<Operation> operations) {
    }

    private A2ui() {
    }

    public static Surface createSurface(
            String surfaceId, List<Map<String, Object>> components, @Nullable Map<String, Object> dataModel) {
        var createSurface = new CreateSurface(surfaceId, CATALOG_ID, components, dataModel);
        return new Surface(surfaceId, List.of(new Operation("1.0", createSurface)));
    }

    /** AG-UI transports A2UI operations as an "a2ui-surface" activity. */
    public static ActivitySnapshotEvent toActivity(String messageId, Surface surface) {
        var content = Map.of("a2ui_operations", surface.operations());
        return new ActivitySnapshotEvent(messageId, "a2ui-surface", content, true, null, null);
    }
}
