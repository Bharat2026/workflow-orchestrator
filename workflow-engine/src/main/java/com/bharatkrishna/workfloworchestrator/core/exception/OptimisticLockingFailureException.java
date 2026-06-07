package com.bharatkrishna.workfloworchestrator.core.exception;

/**
 * Exception thrown when an optimistic locking failure occurs.
 * This happens when trying to update an entity that has been modified by another transaction.
 */
public class OptimisticLockingFailureException extends RuntimeException {

    public OptimisticLockingFailureException(String message) {
        super(message);
    }

    public OptimisticLockingFailureException(String message, Throwable cause) {
        super(message, cause);
    }
}
