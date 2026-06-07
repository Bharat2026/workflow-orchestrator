# Failure Handling Strategy

This document describes how the Workflow Orchestrator handles failures, ensures resilience, and maintains data integrity.

## 1. Retry Policy

The engine supports both **Global** and **Step-Specific** retry policies.

### Configuration
Retries are configured in the `WorkflowDefinition` via `RetryConfig` on each step.

```json
{
  "stepId": "http-request-step",
  "retryConfig": {
    "maxAttempts": 3,
    "backoffType": "EXPONENTIAL",
    "initialIntervalSeconds": 1,
    "maxIntervalSeconds": 10,
    "backoffMultiplier": 2.0,
    "retryableExceptions": ["java.net.SocketTimeoutException", "503 Service Unavailable"]
  }
}
```

### Logic
1.  **Transient Failures**: If an exception matches `retryableExceptions` (or list is empty), the engine calculates the next retry time.
2.  **Backoff**:
    *   `FIXED`: Always waits `initialIntervalSeconds`.
    *   `EXPONENTIAL`: Waits `initialInterval * (multiplier ^ (attempt - 1))`.
3.  **Scheduling**: The step is marked as `FAILED` with a `retryAt` timestamp. The engine will not pick it up until `now() > retryAt`.

## 2. Step Execution Isolation

The engine wraps every step execution in a `try-catch(Throwable)` block.
*   **Safety**: Even `java.lang.Error` (e.g., `OutOfMemoryError` or `AssertionError`) is caught.
*   **Outcome**: The step fails, but the **Workflow Engine process stays alive** to handle other workflows.

## 3. Dead Letter Queue (DLQ)

When a step fails and **exhausts all retries** (or encounters a non-retryable error), it is moved to the **Dead Letter Queue**.

### Storage
*   **Table**: `dead_letter_steps`
*   **Columns**:
    *   `execution_id`: The workflow execution ID.
    *   `step_id`: The failed step ID.
    *   `error_message`: Summary of the error.
    *   `stack_trace`: Full stack trace for debugging.
    *   `created_at`: Timestamp of failure.

### Handling
Currently, items in the DLQ remain there for manual inspection.
*   **Phase 2.3**: API to replay DLQ items.

## 4. Optimistic Locking

To prevent race conditions when multiple threads/instances try to update the same execution:
1.  **Version Column**: `workflow_executions` table has an `entity_version` column.
2.  **Update Strategy**: `UPDATE ... SET version = version + 1 WHERE id = ? AND version = ?`.
3.  **Collision**: If 0 rows are updated, `OptimisticLockingFailureException` is thrown.
4.  **Recovery**: The `WorkflowRunner` catches this exception and retries the *entire polling cycle* (fetching the latest state first).

## 5. Transaction Management

All state transitions are transactional.
*   `JdbcExecutionRepository` uses `connection.setAutoCommit(false)`.
*   Updates to `workflow_executions` and `step_executions` happen atomically.
*   If a DB error occurs, the transaction rolls back, leaving the workflow in a consistent previous state.
