package com.flights42.aiserver.agui;

/** A button the client shows for a suspended tool call. A click sends back the payload. */
public record SuspendOption(String label, Object payload) {
}
