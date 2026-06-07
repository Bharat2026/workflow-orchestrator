package com.bharatkrishna.workfloworchestrator.core.model.enums;

/**
 * Defines the type of a workflow step.
 * Converted from Enum to String constants to allow extensibility (Pluggable Step Types).
 */
public class StepType {
    public static final String START = "START";
    public static final String TASK = "TASK";
    public static final String END = "END";
    
    // Users can define their own types as strings, e.g. "HTTP", "KAFKA", etc.
    
    private StepType() {
        // Prevent instantiation
    }
}