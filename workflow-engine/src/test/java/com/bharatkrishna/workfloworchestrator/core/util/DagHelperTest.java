package com.bharatkrishna.workfloworchestrator.core.util;

import com.bharatkrishna.workfloworchestrator.core.model.StepTransition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DagHelperTest {

    @Test
    void testLinearFlow() {
        // A -> B -> C
        WorkflowStep stepA = new WorkflowStep("A", "task");
        WorkflowStep stepB = new WorkflowStep("B", "task");
        WorkflowStep stepC = new WorkflowStep("C", "task");

        // Use dependsOn
        // B depends on A
        // C depends on B
        // Need to set dependsOn via reflection or constructor if setter is missing?
        // Ah, I added a constructor with dependsOn but no setter.
        // Let's use the full constructor.
        
        // Actually, easier to use transitions for this test since constructor is verbose?
        // No, let's test explicit dependsOn as that's the new feature.
        
        stepB = new WorkflowStep(stepB.getStepId(), "B", "task", null, null, null, null, List.of(stepA.getStepId()));
        stepC = new WorkflowStep(stepC.getStepId(), "C", "task", null, null, null, null, List.of(stepB.getStepId()));

        WorkflowDefinition def = new WorkflowDefinition("Linear", List.of(stepA, stepB, stepC), null, stepA.getStepId());

        DagHelper.validateDag(def);

        // Executable steps
        // Initially, A should be ready
        List<String> ready = DagHelper.getExecutableSteps(def, Set.of(), Set.of());
        assertEquals(1, ready.size());
        assertTrue(ready.contains(stepA.getStepId()));

        // After A completes, B should be ready
        ready = DagHelper.getExecutableSteps(def, Set.of(stepA.getStepId()), Set.of());
        assertEquals(1, ready.size());
        assertTrue(ready.contains(stepB.getStepId()));

        // After B completes, C should be ready
        ready = DagHelper.getExecutableSteps(def, Set.of(stepA.getStepId(), stepB.getStepId()), Set.of());
        assertEquals(1, ready.size());
        assertTrue(ready.contains(stepC.getStepId()));
    }

    @Test
    void testDiamondShape() {
        //   A
        //  / \
        // B   C
        //  \ /
        //   D

        WorkflowStep stepA = new WorkflowStep("A", "task");
        WorkflowStep stepB = new WorkflowStep("B", "task");
        WorkflowStep stepC = new WorkflowStep("C", "task");
        WorkflowStep stepD = new WorkflowStep("D", "task");

        // B depends on A
        stepB = new WorkflowStep(stepB.getStepId(), "B", "task", null, null, null, null, List.of(stepA.getStepId()));
        // C depends on A
        stepC = new WorkflowStep(stepC.getStepId(), "C", "task", null, null, null, null, List.of(stepA.getStepId()));
        // D depends on B and C
        stepD = new WorkflowStep(stepD.getStepId(), "D", "task", null, null, null, null, List.of(stepB.getStepId(), stepC.getStepId()));

        WorkflowDefinition def = new WorkflowDefinition("Diamond", List.of(stepA, stepB, stepC, stepD), null, stepA.getStepId());

        DagHelper.validateDag(def);

        // 1. Start: A is ready
        List<String> ready = DagHelper.getExecutableSteps(def, Set.of(), Set.of());
        assertEquals(1, ready.size());
        assertTrue(ready.contains(stepA.getStepId()));

        // 2. A done: B and C are ready (Parallelism!)
        ready = DagHelper.getExecutableSteps(def, Set.of(stepA.getStepId()), Set.of());
        assertEquals(2, ready.size());
        assertTrue(ready.contains(stepB.getStepId()));
        assertTrue(ready.contains(stepC.getStepId()));

        // 3. B done (C running): Nothing new ready
        ready = DagHelper.getExecutableSteps(def, Set.of(stepA.getStepId(), stepB.getStepId()), Set.of(stepC.getStepId()));
        assertEquals(0, ready.size());

        // 4. B and C done: D is ready
        ready = DagHelper.getExecutableSteps(def, Set.of(stepA.getStepId(), stepB.getStepId(), stepC.getStepId()), Set.of());
        assertEquals(1, ready.size());
        assertTrue(ready.contains(stepD.getStepId()));
    }

    @Test
    void testCycleDetection() {
        // A -> B -> A
        WorkflowStep stepA = new WorkflowStep("A", "task");
        WorkflowStep stepB = new WorkflowStep("B", "task");

        stepB = new WorkflowStep(stepB.getStepId(), "B", "task", null, null, null, null, List.of(stepA.getStepId()));
        // A depends on B (Cycle)
        stepA = new WorkflowStep(stepA.getStepId(), "A", "task", null, null, null, null, List.of(stepB.getStepId()));

        WorkflowDefinition def = new WorkflowDefinition("Cycle", List.of(stepA, stepB), null, stepA.getStepId());

        assertThrows(IllegalArgumentException.class, () -> DagHelper.validateDag(def));
    }
    
    @Test
    void testGlobalTransitions() {
        // A -> B defined via global transitions
        WorkflowStep stepA = new WorkflowStep("A", "task");
        WorkflowStep stepB = new WorkflowStep("B", "task");
        
        StepTransition trans = new StepTransition(stepA.getStepId(), stepB.getStepId(), null);
        
        WorkflowDefinition def = new WorkflowDefinition("GlobalTrans", List.of(stepA, stepB), List.of(trans), stepA.getStepId());
        
        DagHelper.validateDag(def);
        
        // A done -> B ready
        List<String> ready = DagHelper.getExecutableSteps(def, Set.of(stepA.getStepId()), Set.of());
        assertTrue(ready.contains(stepB.getStepId()));
    }
}
