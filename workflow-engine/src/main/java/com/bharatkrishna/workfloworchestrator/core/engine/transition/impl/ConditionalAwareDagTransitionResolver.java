package com.bharatkrishna.workfloworchestrator.core.engine.transition.impl;

import com.bharatkrishna.workfloworchestrator.core.engine.transition.TransitionResolver;
import com.bharatkrishna.workfloworchestrator.core.expression.ExpressionContext;
import com.bharatkrishna.workfloworchestrator.core.expression.ExpressionEvaluator;
import com.bharatkrishna.workfloworchestrator.core.expression.ExpressionParser;
import com.bharatkrishna.workfloworchestrator.core.model.StepTransition;
import com.bharatkrishna.workfloworchestrator.core.model.TransitionCondition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.transition.ConditionalTransition;
import com.bharatkrishna.workfloworchestrator.core.context.ExecutionContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Transition resolver that supports both:
 * 1. Conditional transitions (Phase 3) - DSL-based conditions on steps
 * 2. Definition transitions (Phase 1-2) - ALWAYS transitions in workflow definition
 * 
 * Resolution order:
 * 1. Check ConditionalTransitions on current step
 *    - If any condition evaluates to true, return its first target step
 * 2. Fall back to definition transitions (ALWAYS)
 * 3. Return null if no transition found
 * 
 * Backward compatible: Non-conditional workflows work unchanged.
 */
public class ConditionalAwareDagTransitionResolver implements TransitionResolver {
    
    private static final Logger logger = LoggerFactory.getLogger(ConditionalAwareDagTransitionResolver.class);
    
    private final ExpressionParser expressionParser;
    private final ExpressionEvaluator expressionEvaluator;
    
    public ConditionalAwareDagTransitionResolver(ExpressionParser expressionParser, ExpressionEvaluator expressionEvaluator) {
        this.expressionParser = expressionParser;
        this.expressionEvaluator = expressionEvaluator;
    }
    
    @Override
    public String resolveNextStepId(WorkflowStep currentStep, ExecutionContext context, WorkflowDefinition definition) {
        
        // Phase 3: Check ConditionalTransitions on the step first
        if (currentStep.getConditionalTransitions() != null && !currentStep.getConditionalTransitions().isEmpty()) {
            String nextStepFromCondition = resolveConditionalTransition(currentStep, context);
            if (nextStepFromCondition != null) {
                logger.debug("Resolved conditional transition for step {}: {}", currentStep.getStepId(), nextStepFromCondition);
                return nextStepFromCondition;
            }
        }
        
        // Phase 1-2 Backward Compatibility: Fall back to definition transitions
        if (definition != null && definition.getTransitions() != null && !definition.getTransitions().isEmpty()) {
            for (StepTransition t : definition.getTransitions()) {
                if (!t.getFromStepId().equals(currentStep.getStepId())) {
                    continue;
                }
                
                // Only ALWAYS transitions are supported in v0
                if (t.getCondition() == TransitionCondition.ALWAYS) {
                    logger.debug("Resolved definition transition for step {}: {}", currentStep.getStepId(), t.getToStepId());
                    return t.getToStepId();
                }
            }
        }
        
        logger.debug("No transition found for step {}", currentStep.getStepId());
        return null;
    }
    
    /**
     * Resolves conditional transitions on the current step.
     * 
     * Logic:
     * 1. Iterate through ConditionalTransitions
     * 2. For each transition:
     *    - If no condition, it's an unconditional path (execute always)
     *    - If condition exists, evaluate it against the ExecutionContext
     * 3. Return the first target step of the first matching transition
     * 4. If no transitions match, return null
     * 
     * @param currentStep Step with conditional transitions
     * @param context Execution context for variable resolution
     * @return Next step ID, or null if no transition matches
     */
    private String resolveConditionalTransition(WorkflowStep currentStep, ExecutionContext context) {
        for (ConditionalTransition transition : currentStep.getConditionalTransitions()) {
            boolean conditionMatches = false;
            
            try {
                if (!transition.hasCondition()) {
                    // No condition = always execute (unconditional path)
                    logger.debug("Unconditional transition for step {}", currentStep.getStepId());
                    conditionMatches = true;
                } else {
                    // Evaluate condition expression
                    String condition = transition.getCondition();
                    Object result = evaluateCondition(condition, context);
                    
                    // Check if result is truthy
                    conditionMatches = isTruthy(result);
                    
                    logger.debug("Condition '{}' evaluated to {} for step {}", 
                            condition, result, currentStep.getStepId());
                }
                
                if (conditionMatches) {
                    // Return first target step
                    if (transition.hasTargets()) {
                        return transition.getTargetSteps().get(0);
                    }
                }
            } catch (Exception e) {
                logger.error("Error evaluating conditional transition for step {}: {}", 
                        currentStep.getStepId(), e.getMessage(), e);
                // Continue to next transition on error
            }
        }
        
        return null;
    }
    
    /**
     * Evaluates a condition expression string using the expression engine.
     * 
     * @param condition Expression string (e.g., "amount > 1000")
     * @param context Runtime context with variables
     * @return Result of evaluation
     */
    private Object evaluateCondition(String condition, ExecutionContext context) {
        // Create a wrapper context that bridges ExecutionContext to ExpressionContext
        ExpressionContext exprContext = new ExpressionContext();
        
        // If context has step output, use that as variables
        if (context != null) {
            // Try to get step outputs which contain workflow state
            try {
                java.util.Map<String, Object> stepOutputs = context.getStepOutput("");  // Current step
                if (stepOutputs != null) {
                    for (String key : stepOutputs.keySet()) {
                        exprContext.set(key, stepOutputs.get(key));
                    }
                }
            } catch (Exception e) {
                // If this fails, continue - it might not have step outputs
            }
        }
        
        // Parse and evaluate
        var expr = expressionParser.parse(condition);
        return expressionEvaluator.evaluate(expr, exprContext);
    }
    
    /**
     * Determines if a value is truthy for transition evaluation.
     * 
     * Truthy values:
     * - true (boolean)
     * - Non-zero numbers
     * - Non-null objects
     * 
     * Falsy values:
     * - false (boolean)
     * - 0, 0.0 (numbers)
     * - null
     * 
     * @param value Value to check
     * @return true if truthy, false otherwise
     */
    private boolean isTruthy(Object value) {
        if (value == null) {
            return false;
        }
        
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        
        if (value instanceof Number) {
            double numValue = ((Number) value).doubleValue();
            return numValue != 0;
        }
        
        // Any other non-null object is truthy
        return true;
    }
}
