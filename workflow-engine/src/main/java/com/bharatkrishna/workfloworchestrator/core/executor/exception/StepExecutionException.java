package com.bharatkrishna.workfloworchestrator.core.executor.exception;

public class StepExecutionException extends RuntimeException {
    public StepExecutionException(String message, Throwable cause) {
        super(message, cause);
    }
}
