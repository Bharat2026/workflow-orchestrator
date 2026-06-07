package com.bharatkrishna.workfloworchestrator.core.expression.exception;

/**
 * Thrown when expression evaluation fails.
 * Indicates a runtime error during expression evaluation (e.g., variable not found, type mismatch).
 */
public class ExpressionEvaluationException extends RuntimeException {
    
    public ExpressionEvaluationException(String message) {
        super(message);
    }
    
    public ExpressionEvaluationException(String message, Throwable cause) {
        super(message, cause);
    }
}
