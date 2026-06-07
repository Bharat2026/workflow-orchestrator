package com.bharatkrishna.workfloworchestrator.runtime.service;

import com.bharatkrishna.workfloworchestrator.core.engine.transition.impl.ConditionalAwareDagTransitionResolver;
import com.bharatkrishna.workfloworchestrator.core.expression.ExpressionContext;
import com.bharatkrishna.workfloworchestrator.core.expression.ExpressionEvaluator;
import com.bharatkrishna.workfloworchestrator.core.expression.ExpressionParser;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.model.enums.StepType;
import com.bharatkrishna.workfloworchestrator.core.transition.ConditionalTransition;
import com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for conditional branching in workflows.
 * Tests the ConditionalAwareDagTransitionResolver which powers conditional step execution.
 */
public class Phase3ConditionalBranchingIntegrationTest {
    
    private ConditionalAwareDagTransitionResolver resolver;
    private ExpressionParser expressionParser;
    private ExpressionEvaluator expressionEvaluator;
    
    @BeforeEach
    public void setUp() {
        this.expressionParser = new ExpressionParser();
        this.expressionEvaluator = new ExpressionEvaluator();
        this.resolver = new ConditionalAwareDagTransitionResolver(expressionParser, expressionEvaluator);
    }
    
    // ===================== Simple Conditional Tests =====================
    
    @Test
    public void testConditionalTransition_SimpleBooleanCondition_True() {
        // Setup: Create a step with a conditional transition
        WorkflowStep step = new WorkflowStep("EvaluateOrder", "evaluate", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("amount > 1000")
            .addTarget("ManualApproval")
            .build());
        
        // Create an execution context with amount = 1500
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        context.setStateValue("amount", 1500);
        
        // Resolve: Should take the ManualApproval path
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertEquals("ManualApproval", nextStep, "Should branch to ManualApproval when amount > 1000");
    }
    
    @Test
    public void testConditionalTransition_SimpleBooleanCondition_False() {
        // Setup: Create a step with a conditional transition
        WorkflowStep step = new WorkflowStep("EvaluateOrder", "evaluate", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("amount > 1000")
            .addTarget("ManualApproval")
            .build());
        
        // Create an execution context with amount = 500 (less than threshold)
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        context.setStateValue("amount", 500);
        
        // Resolve: Condition is false, should return null
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertNull(nextStep, "Should not branch when condition is false");
    }
    
    @Test
    public void testConditionalTransition_UnconditionalPath() {
        // Setup: Create a transition with no condition (always execute)
        WorkflowStep step = new WorkflowStep("Process", "process", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .addTarget("Complete")
            .build());
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        
        // Resolve: Unconditional transition should always be taken
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertEquals("Complete", nextStep, "Unconditional transition should always be taken");
    }
    
    // ===================== Complex Conditional Tests =====================
    
    @Test
    public void testConditionalTransition_ComplexCondition_AndOperator() {
        // Setup: Complex condition with AND
        WorkflowStep step = new WorkflowStep("EvaluateRequest", "eval", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("amount > 1000 && vip == true")
            .addTarget("VIPService")
            .build());
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        context.setStateValue("amount", 1500);
        context.setStateValue("vip", true);
        
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertEquals("VIPService", nextStep, "Should branch when all AND conditions are true");
    }
    
    @Test
    public void testConditionalTransition_ComplexCondition_OrOperator() {
        // Setup: Complex condition with OR
        WorkflowStep step = new WorkflowStep("RoutingDecision", "route", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("priority == \"HIGH\" || amount > 5000")
            .addTarget("ExpressService")
            .build());
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        context.setStateValue("priority", "LOW");
        context.setStateValue("amount", 6000);  // This makes OR true
        
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertEquals("ExpressService", nextStep, "Should branch when at least one OR condition is true");
    }
    
    @Test
    public void testConditionalTransition_ComplexCondition_ParenthesizedExpression() {
        // Setup: Complex condition with parentheses
        WorkflowStep step = new WorkflowStep("Decision", "decide", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("(amount > 1000 && vip == true) || amount > 5000")
            .addTarget("PremiumQueue")
            .build());
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        context.setStateValue("amount", 6000);
        context.setStateValue("vip", false);  // VIP is false, but amount > 5000 makes expression true
        
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertEquals("PremiumQueue", nextStep, "Should evaluate parenthesized expressions correctly");
    }
    
    // ===================== Multiple Conditional Paths =====================
    
    @Test
    public void testConditionalTransition_MultipleTransitions_FirstMatches() {
        // Setup: Multiple conditional transitions on one step
        WorkflowStep step = new WorkflowStep("Route", "route", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("status == \"URGENT\"")
            .addTarget("FastTrack")
            .build());
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("status == \"NORMAL\"")
            .addTarget("StandardTrack")
            .build());
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("status == \"DEFERRED\"")
            .addTarget("DeferredTrack")
            .build());
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        context.setStateValue("status", "URGENT");
        
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertEquals("FastTrack", nextStep, "Should use first matching transition");
    }
    
    @Test
    public void testConditionalTransition_MultipleTransitions_SecondMatches() {
        // Setup: Multiple transitions, second one matches
        WorkflowStep step = new WorkflowStep("Route", "route", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("status == \"URGENT\"")
            .addTarget("FastTrack")
            .build());
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("status == \"NORMAL\"")
            .addTarget("StandardTrack")
            .build());
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        context.setStateValue("status", "NORMAL");
        
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertEquals("StandardTrack", nextStep, "Should use second matching transition");
    }
    
    @Test
    public void testConditionalTransition_MultipleTargets() {
        // Setup: Single condition with multiple targets (returns first)
        WorkflowStep step = new WorkflowStep("Process", "process", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("success == true")
            .addTarget("Notify")
            .addTarget("Log")  // Multiple targets, but only first is returned
            .build());
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        context.setStateValue("success", true);
        
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertEquals("Notify", nextStep, "Should return first target when multiple are defined");
    }
    
    // ===================== Backward Compatibility Tests =====================
    
    @Test
    public void testConditionalTransition_NoConditionalTransitions() {
        // Setup: Step with no conditional transitions (backward compatibility)
        WorkflowStep step = new WorkflowStep("SimpleStep", "simple", StepType.TASK);
        // No conditional transitions added
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        
        // Resolve: Should return null (no transitions defined)
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertNull(nextStep, "Step with no transitions should return null");
    }
    
    @Test
    public void testConditionalTransition_EmptyConditionalTransitionsList() {
        // Setup: Step with empty transitions list
        WorkflowStep step = new WorkflowStep("EmptyStep", "empty", StepType.TASK);
        // Verify the list is empty but not null
        assertTrue(step.getConditionalTransitions().isEmpty(), "New steps should have empty list");
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertNull(nextStep, "Empty transitions list should return null");
    }
    
    // ===================== Type Coercion Tests =====================
    
    @Test
    public void testConditionalTransition_TypeCoercion_StringToNumber() {
        // Setup: String value compared with number
        WorkflowStep step = new WorkflowStep("CheckLimit", "check", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("amount > 1000")  // Comparing string "1500" with number 1000
            .addTarget("HighValue")
            .build());
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        context.setStateValue("amount", "1500");  // String value
        
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertEquals("HighValue", nextStep, "Should coerce string to number for comparison");
    }
    
    @Test
    public void testConditionalTransition_TypeCoercion_BooleanInExpression() {
        // Setup: Boolean in numeric context
        WorkflowStep step = new WorkflowStep("BoolCheck", "check", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("isActive == true")
            .addTarget("Activate")
            .build());
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        context.setStateValue("isActive", true);
        
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        assertEquals("Activate", nextStep, "Should handle boolean values in conditions");
    }
    
    // ===================== Edge Cases =====================
    
    @Test
    public void testConditionalTransition_NullContext() {
        // Setup: No context provided
        WorkflowStep step = new WorkflowStep("SimpleStep", "simple", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .addTarget("Complete")  // Unconditional
            .build());
        
        // Resolve with null context
        String nextStep = resolver.resolveNextStepId(step, null, null);
        assertEquals("Complete", nextStep, "Unconditional transitions should work with null context");
    }
    
    @Test
    public void testConditionalTransition_MissingVariable() {
        // Setup: Condition references variable that doesn't exist in context
        WorkflowStep step = new WorkflowStep("CheckVar", "check", StepType.TASK);
        step.addConditionalTransition(ConditionalTransition.builder()
            .condition("missingVar > 100")
            .addTarget("Branch")
            .build());
        
        ExecutionContext context = new ExecutionContext("exec1", "workflow1");
        // missingVar is not set
        
        // Should handle gracefully
        String nextStep = resolver.resolveNextStepId(step, new RuntimeContextAdapter(context), null);
        // Missing variable evaluates to null, which is falsy
        assertNull(nextStep, "Missing variable should evaluate to falsy");
    }
    
    // Adapter to bridge runtime ExecutionContext to core ExecutionContext used by resolver
    private static class RuntimeContextAdapter implements com.bharatkrishna.workfloworchestrator.core.context.ExecutionContext {
        private final com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext runtimeCtx;

        RuntimeContextAdapter(com.bharatkrishna.workfloworchestrator.runtime.model.ExecutionContext runtimeCtx) {
            this.runtimeCtx = runtimeCtx;
        }

        @Override
        public String getWorkflowId() {
            return runtimeCtx == null ? null : runtimeCtx.getWorkflowId();
        }

        @Override
        public String getCurrentStepId() {
            return null; // Not tracked in runtime test adapter
        }

        @Override
        public com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus getStepStatus(String stepId) {
            return com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus.PENDING;
        }

        @Override
        public java.util.Map<String, Object> getStepOutput(String stepId) {
            if (runtimeCtx == null) return java.util.Collections.emptyMap();
            if (stepId == null || stepId.isEmpty()) {
                // Expose shared workflow state as variables for expression evaluation
                return runtimeCtx.getState();
            }
            return runtimeCtx.getStepOutput(stepId);
        }
    }
}
