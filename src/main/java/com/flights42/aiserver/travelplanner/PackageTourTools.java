package com.flights42.aiserver.travelplanner;

import java.util.List;

import com.flights42.aiserver.agui.RunContext;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Offers the package tour workflow as a tool. */
@Component
public class PackageTourTools {

    private final PackageTourWorkflow workflow;

    public PackageTourTools(PackageTourWorkflow workflow) {
        this.workflow = workflow;
    }

    @Tool(description = """
            Takes a rough plan, loads flights and hotels for it deterministically, then lets an
            agent build the final travel plan. Returns the final plan: summary, flights, hotels.
            """)
    public TravelPlan packageTourWorkflow(
            @ToolParam(description = "The original user request, verbatim.") String userPrompt,
            @ToolParam(description = "Cities the traveller wants to stay in.") List<RoughPlan.City> hotels,
            @ToolParam(description = "Flight legs in travel order.") List<RoughPlan.Leg> flights,
            ToolContext toolContext) {
        var progress = new WorkflowProgress(RunContext.from(toolContext));
        progress.started();
        try {
            var plan = workflow.run(new RoughPlan(userPrompt, hotels, flights), progress);
            progress.completed(plan);
            return plan;
        }
        catch (RuntimeException e) {
            progress.failed();
            throw e;
        }
    }
}
