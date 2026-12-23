package com.flights42.aiserver.travelplanner;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.agui.community.core.event.ActivitySnapshotEvent;
import com.flights42.aiserver.agui.RunContext;

/**
 * Streams the progress of the workflow to the client.
 *
 * The client was written for Mastra's background tasks: it reads the progress
 * from an activity of type "mastra-background-task" whose outputs are
 * Mastra-style stream chunks.
 */
class WorkflowProgress implements PackageTourWorkflow.Progress {

    private final RunContext run;

    private final String toolCallId;

    private final String taskId = UUID.randomUUID().toString();

    private final List<Object> outputs = new ArrayList<>();

    WorkflowProgress(RunContext run) {
        this.run = run;
        this.toolCallId = run.toolCallId();
    }

    @Override
    public void stepStarted(String step) {
        add(Map.of("type", "workflow-step-start", "payload", Map.of("id", step)));
    }

    @Override
    public void stepFinished(String step) {
        add(Map.of("type", "workflow-step-result", "payload", Map.of("id", step)));
    }

    @Override
    public void serviceCalled(String step, String tool, Object args, Object result) {
        var call = Map.of("step", step, "tool", tool, "args", args, "result", result);
        add(Map.of("type", "data-service-call", "data", call));
    }

    void started() {
        send("started", Map.of());
    }

    void completed(TravelPlan plan) {
        send("completed", Map.of("result", plan));
    }

    void failed() {
        send("failed", Map.of());
    }

    private void add(Object chunk) {
        outputs.add(chunk);
        send("running", Map.of());
    }

    private void send(String status, Map<String, Object> extra) {
        var content = new LinkedHashMap<String, Object>(extra);
        content.put("taskId", taskId);
        content.put("toolName", "packageTourWorkflow");
        content.put("toolCallId", toolCallId);
        content.put("status", status);
        content.put("outputs", List.copyOf(outputs));

        run.send(new ActivitySnapshotEvent("background-task-" + taskId, "mastra-background-task", content, true, null, null));
    }
}
