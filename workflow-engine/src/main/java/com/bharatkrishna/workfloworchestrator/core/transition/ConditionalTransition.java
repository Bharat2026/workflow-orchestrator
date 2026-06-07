package com.bharatkrishna.workfloworchestrator.core.transition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Represents a conditional transition in a workflow.
 * 
 * A transition consists of:
 * - An optional condition expression (evaluated at runtime)
 * - A list of target steps (executed if condition is true)
 * 
 * Example:
 *   if (orderAmount > 1000) then execute [ManualApproval]
 *   if (status == "PENDING") then execute [ProcessPayment, SendNotification]
 */
public class ConditionalTransition {
    
    private final String condition;  // Optional: null means always execute
    private final List<String> targetSteps;
    
    private ConditionalTransition(String condition, List<String> targetSteps) {
        this.condition = condition;
        this.targetSteps = Collections.unmodifiableList(new ArrayList<>(targetSteps));
    }
    
    /**
     * Gets the condition expression.
     * 
     * @return Condition expression, or null if no condition (always execute)
     */
    public String getCondition() {
        return condition;
    }
    
    /**
     * Checks if this transition has a condition.
     * 
     * @return true if condition is present
     */
    public boolean hasCondition() {
        return condition != null && !condition.trim().isEmpty();
    }
    
    /**
     * Gets the target steps for this transition.
     * 
     * @return Unmodifiable list of target step IDs
     */
    public List<String> getTargetSteps() {
        return targetSteps;
    }
    
    /**
     * Checks if this transition has any target steps.
     * 
     * @return true if at least one target step
     */
    public boolean hasTargets() {
        return !targetSteps.isEmpty();
    }
    
    /**
     * Creates a builder for ConditionalTransition.
     * 
     * @return Builder instance
     */
    public static Builder builder() {
        return new Builder();
    }
    
    @Override
    public String toString() {
        if (hasCondition()) {
            return String.format("ConditionalTransition(if: %s → %s)", condition, targetSteps);
        } else {
            return String.format("ConditionalTransition(always → %s)", targetSteps);
        }
    }
    
    /**
     * Builder for ConditionalTransition.
     */
    public static class Builder {
        private String condition;
        private final List<String> targetSteps = new ArrayList<>();
        
        /**
         * Sets the condition expression.
         * 
         * @param condition Expression to evaluate
         * @return Builder for chaining
         */
        public Builder condition(String condition) {
            this.condition = condition;
            return this;
        }
        
        /**
         * Adds a target step.
         * 
         * @param stepId Step ID to execute if condition is true
         * @return Builder for chaining
         */
        public Builder addTarget(String stepId) {
            Objects.requireNonNull(stepId, "Target step ID cannot be null");
            this.targetSteps.add(stepId);
            return this;
        }
        
        /**
         * Adds multiple target steps.
         * 
         * @param stepIds Step IDs to execute if condition is true
         * @return Builder for chaining
         */
        public Builder addTargets(String... stepIds) {
            for (String stepId : stepIds) {
                addTarget(stepId);
            }
            return this;
        }
        
        /**
         * Builds the ConditionalTransition.
         * 
         * @return ConditionalTransition instance
         * @throws IllegalStateException if no target steps are defined
         */
        public ConditionalTransition build() {
            if (targetSteps.isEmpty()) {
                throw new IllegalStateException("ConditionalTransition must have at least one target step");
            }
            return new ConditionalTransition(condition, targetSteps);
        }
    }
}
