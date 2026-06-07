package com.bharatkrishna.workfloworchestrator.core.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

public class StepTransition {

    private String fromStepId;
    private String toStepId;
    private TransitionCondition condition;

    public StepTransition(String fromStepId, String toStepId) {
        this(fromStepId, toStepId, TransitionCondition.ALWAYS);
    }

    @JsonCreator
    public StepTransition(
            @JsonProperty("fromStepId") String fromStepId,
            @JsonProperty("toStepId") String toStepId,
            @JsonProperty("condition") TransitionCondition condition
    ) {
        this.fromStepId = fromStepId;
        this.toStepId = toStepId;
        this.condition = condition != null ? condition : TransitionCondition.ALWAYS;
    }

    public String getFromStepId() {
        return fromStepId;
    }

    public String getToStepId() {
        return toStepId;
    }

    public TransitionCondition getCondition() {
        return condition;
    }
}
