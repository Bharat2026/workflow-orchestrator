package com.bharatkrishna.workfloworchestrator.core.engine.exception;


public class WorkflowValidationException extends RuntimeException {
public WorkflowValidationException(String message) {
super(message);
}
}



// Purpose:
// - Thrown when workflow definition or instance is invalid
// - Fail fast before execution starts