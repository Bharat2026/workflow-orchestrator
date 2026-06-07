package com.bharatkrishna.workfloworchestrator.runtime.event;

/**
 * Status of an event within the workflow system.
 * 
 * PENDING: Event received, not yet processed
 * PROCESSED: Event was successfully matched to a workflow step
 * FAILED: Event matching or processing failed
 * TIMEOUT: Event was not handled within the timeout window
 * DUPLICATE: Event was identified as duplicate of already-processed event
 */
public enum EventStatus {
    PENDING,
    PROCESSED,
    FAILED,
    TIMEOUT,
    DUPLICATE
}
