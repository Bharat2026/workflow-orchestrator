package com.bharatkrishna.workfloworchestrator.core.util;

import com.bharatkrishna.workfloworchestrator.core.model.StepTransition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Utility for Directed Acyclic Graph (DAG) operations on workflows.
 * Handles dependency resolution and cycle detection.
 */
public class DagHelper {

    /**
     * Builds a map of StepID -> Set of Parent StepIDs (Dependencies).
     * Merges explicit 'dependsOn' and implicit dependencies from 'transitions'.
     */
    public static Map<String, Set<String>> buildDependencyGraph(WorkflowDefinition definition) {
        Map<String, Set<String>> dependencies = new HashMap<>();

        // Initialize all steps
        for (WorkflowStep step : definition.getSteps()) {
            dependencies.put(step.getStepId(), new HashSet<>());
        }

        // 1. Process explicit dependencies
        for (WorkflowStep step : definition.getSteps()) {
            if (step.getDependsOn() != null) {
                for (String parentId : step.getDependsOn()) {
                    if (dependencies.containsKey(parentId)) {
                        dependencies.get(step.getStepId()).add(parentId);
                    } else {
                        throw new IllegalArgumentException("Step " + step.getStepId() + " depends on unknown step " + parentId);
                    }
                }
            }
        }

        // 2. Process transitions (A -> B implies B depends on A)
        // Check step-level transitions
        for (WorkflowStep step : definition.getSteps()) {
            if (step.getTransitions() != null) {
                for (StepTransition transition : step.getTransitions()) {
                    String targetId = transition.getToStepId();
                    if (targetId != null && dependencies.containsKey(targetId)) {
                        dependencies.get(targetId).add(step.getStepId());
                    }
                }
            }
        }

        // 3. Process global transitions from WorkflowDefinition
        if (definition.getTransitions() != null) {
            for (StepTransition transition : definition.getTransitions()) {
                String from = transition.getFromStepId();
                String to = transition.getToStepId();
                
                if (from != null && to != null) {
                    if (dependencies.containsKey(to)) {
                        dependencies.get(to).add(from);
                    } else {
                        // This might happen if 'to' step is not in the steps list?
                        // Should we validate that all steps in transitions exist?
                        // For now, let's assume they might be valid or handled by validation.
                        // But if we want a complete graph, we should probably warn or throw.
                        // Let's add it if the step exists.
                    }
                }
            }
        }

        return dependencies;
    }

    /**
     * Validates that the workflow is a valid DAG (no cycles).
     * @throws IllegalArgumentException if a cycle is detected.
     */
    public static void validateDag(WorkflowDefinition definition) {
        Map<String, Set<String>> dependencies = buildDependencyGraph(definition);
        
        // 1. Validate that all dependencies exist
        for (Map.Entry<String, Set<String>> entry : dependencies.entrySet()) {
            String stepId = entry.getKey();
            for (String parentId : entry.getValue()) {
                if (!dependencies.containsKey(parentId)) {
                    throw new IllegalArgumentException("Step " + stepId + " depends on unknown step " + parentId);
                }
            }
        }

        // 2. Detect cycles
        detectCycles(dependencies);
    }

    private static void detectCycles(Map<String, Set<String>> dependencies) {
        // To detect cycles, we need the adjacency list (A -> children), not dependencies (A <- parents).
        // Let's invert the graph.
        Map<String, List<String>> adjacencyList = new HashMap<>();
        for (String node : dependencies.keySet()) {
            adjacencyList.put(node, new ArrayList<>());
        }

        for (Map.Entry<String, Set<String>> entry : dependencies.entrySet()) {
            String child = entry.getKey();
            for (String parent : entry.getValue()) {
                if (adjacencyList.containsKey(parent)) {
                    adjacencyList.get(parent).add(child);
                }
            }
        }

        Set<String> visited = new HashSet<>();
        Set<String> recursionStack = new HashSet<>();
        Set<String> safeNodes = new HashSet<>(); // Optimization: nodes already checked and safe

        for (String node : adjacencyList.keySet()) {
            if (hasCycle(node, adjacencyList, visited, recursionStack, safeNodes)) {
                throw new IllegalArgumentException("Cycle detected in workflow definition involving step: " + node);
            }
        }
    }

    private static boolean hasCycle(String node, Map<String, List<String>> adj, Set<String> visited, Set<String> recursionStack, Set<String> safeNodes) {
        if (safeNodes.contains(node)) {
            return false;
        }
        if (recursionStack.contains(node)) {
            return true;
        }
        if (visited.contains(node)) {
            return false;
        }

        visited.add(node);
        recursionStack.add(node);

        if (adj.containsKey(node)) {
            for (String neighbor : adj.get(node)) {
                if (hasCycle(neighbor, adj, visited, recursionStack, safeNodes)) {
                    return true;
                }
            }
        }

        recursionStack.remove(node);
        safeNodes.add(node);
        return false;
    }

    /**
     * Identifies steps that are ready to execute given the current execution state.
     * @param definition The workflow definition
     * @param completedStepIds Set of step IDs that have successfully completed
     * @param runningStepIds Set of step IDs that are currently running (or queued)
     * @return List of step IDs that are ready to be scheduled
     */
    public static List<String> getExecutableSteps(WorkflowDefinition definition, Set<String> completedSteps, Set<String> runningSteps) {
        System.out.println("DEBUG: DagHelper checking. Completed: " + completedSteps + ", Running: " + runningSteps);
        Map<String, Set<String>> dependencies = buildDependencyGraph(definition);
        List<String> executable = definition.getSteps().stream()
                .filter(step -> !completedSteps.contains(step.getStepId()))
                .filter(step -> !runningSteps.contains(step.getStepId()))
                .filter(step -> dependencies.get(step.getStepId()).stream().allMatch(completedSteps::contains))
                .map(WorkflowStep::getStepId)
                .collect(Collectors.toList());
        System.out.println("DEBUG: DagHelper found executable: " + executable);
        return executable;
    }
}
