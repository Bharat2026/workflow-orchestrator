package com.bharatkrishna.workfloworchestrator.core.expression.exception;

/**
 * Thrown when expression parsing fails.
 * Indicates a syntax error in the expression string.
 */
public class ExpressionParseException extends RuntimeException {
    
    public ExpressionParseException(String message) {
        super(message);
    }
    
    public ExpressionParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
