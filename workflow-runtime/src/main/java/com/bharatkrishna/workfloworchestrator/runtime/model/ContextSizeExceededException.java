package com.bharatkrishna.workfloworchestrator.runtime.model;

/**
 * Thrown when an ExecutionContext exceeds the maximum allowed size (10MB).
 * 
 * This is a runtime exception to prevent execution contexts from consuming
 * excessive memory and causing system resource exhaustion.
 */
public class ContextSizeExceededException extends RuntimeException {
    
    public ContextSizeExceededException(String message) {
        super(message);
    }

    public ContextSizeExceededException(String message, Throwable cause) {
        super(message, cause);
    }
}
