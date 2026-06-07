package com.bharatkrishna.workfloworchestrator.core.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;


/**
 * Immutable definition of a workflow.
 * This is NOT runtime state.
 */
public class WorkflowDefinition {

    private final String name;
    private final int version;
    private final List<WorkflowStep> steps;
    private final List<StepTransition> transitions;
    private final String startStepId;

    @JsonCreator
    public WorkflowDefinition(
            @JsonProperty("name") String name,
            @JsonProperty("version") int version,
            @JsonProperty("steps") List<WorkflowStep> steps,
            @JsonProperty("transitions") List<StepTransition> transitions,
            @JsonProperty("startStepId") String startStepId
    ) {
        this.name = name;
        this.version = version;
        this.steps = steps;
        this.transitions = transitions;
        this.startStepId = startStepId;
    }

    public WorkflowDefinition(
            String name,
            List<WorkflowStep> steps,
            List<StepTransition> transitions,
            String startStepId
    ) {
        this(name, 1, steps, transitions, startStepId);
    }

    public String getName() {
        return name;
    }

    public int getVersion() {
        return version;
    }

    public List<WorkflowStep> getSteps() {
        return steps;
    }

    public List<StepTransition> getTransitions() {
        return transitions;
    }

    public String getStartStepId() {
        return startStepId;
    }
}
