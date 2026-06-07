/**
 * One node inside a workflow graph.
 * Steps are connected via transitions.
 */

package com.bharatkrishna.workfloworchestrator.core.model;

import com.bharatkrishna.workfloworchestrator.core.model.enums.StepType;
import com.bharatkrishna.workfloworchestrator.core.transition.ConditionalTransition;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;


import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import java.util.Map;

public class WorkflowStep {

    private final String stepId;
    private String name;
    private String type;
    private Map<String, Object> config; // step-specific configuration
    private List<StepTransition> transitions;
    private RetryConfig retryConfig;
    private Long timeoutSeconds;
    private List<String> dependsOn; // V3: DAG dependencies
    private List<ConditionalTransition> conditionalTransitions; // V3.5: Conditional branching

    public WorkflowStep(String name, String type) {
        this(UUID.randomUUID().toString(), name, type);
    }

    public WorkflowStep(String stepId, String name, String type) {
        this.stepId = stepId;
        this.name = name;
        this.type = type;
        this.transitions = List.of();
        this.dependsOn = List.of();
        this.conditionalTransitions = new ArrayList<>();
    }

    @JsonCreator
    public WorkflowStep(
            @JsonProperty("stepId") String stepId,
            @JsonProperty("name") String name,
            @JsonProperty("type") String type,
            @JsonProperty("config") Map<String, Object> config,
            @JsonProperty("transitions") List<StepTransition> transitions,
            @JsonProperty("retryConfig") RetryConfig retryConfig,
            @JsonProperty("timeoutSeconds") Long timeoutSeconds,
            @JsonProperty("dependsOn") List<String> dependsOn
    ) {
        this.stepId = stepId;
        this.name = name;
        this.type = type;
        this.config = config;
        this.transitions = transitions != null ? transitions : List.of();
        this.retryConfig = retryConfig;
        this.timeoutSeconds = timeoutSeconds;
        this.dependsOn = dependsOn != null ? dependsOn : List.of();
    }

    // Add a constructor for backward compatibility or simple usage
    public WorkflowStep(
            String stepId,
            String name,
            String type,
            Map<String, Object> config,
            List<StepTransition> transitions
    ) {
        this(stepId, name, type, config, transitions, null, null, null);
    }

    public WorkflowStep(
            String stepId,
            String name,
            String type,
            Map<String, Object> config,
            List<StepTransition> transitions,
            RetryConfig retryConfig
    ) {
        this(stepId, name, type, config, transitions, retryConfig, null, null);
    }

    public WorkflowStep(
            String stepId,
            String name,
            String type,
            Map<String, Object> config,
            List<StepTransition> transitions,
            RetryConfig retryConfig,
            Long timeoutSeconds
    ) {
        this(stepId, name, type, config, transitions, retryConfig, timeoutSeconds, null);
    }

    public String getStepId() {
        return stepId;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public Map<String, Object> getConfig() {
        return config;
    }

    public List<StepTransition> getTransitions() {
        return transitions;
    }

    public RetryConfig getRetryConfig() {
        return retryConfig;
    }

    public Long getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public List<String> getDependsOn() {
        return dependsOn;
    }

    /**
     * Gets conditional transitions for this step.
     * These are evaluated at runtime to determine which steps execute next.
     * 
     * @return List of conditional transitions (may be empty)
     */
    public List<ConditionalTransition> getConditionalTransitions() {
        return conditionalTransitions;
    }

    /**
     * Adds a conditional transition to this step.
     * 
     * @param transition Conditional transition to add
     */
    public void addConditionalTransition(ConditionalTransition transition) {
        if (this.conditionalTransitions == null) {
            this.conditionalTransitions = new ArrayList<>();
        }
        this.conditionalTransitions.add(transition);
    }
}