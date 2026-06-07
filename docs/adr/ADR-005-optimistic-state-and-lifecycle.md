# ADR 005: Optimistic State Consistency and Lifecycle Tracking

## Status
Accepted

## Context
During the deep analysis of the V1 `DurableWorkflowEngine`, two critical gaps were identified:
1.  **Concurrency Risk**: There was no check to prevent multiple threads from executing the same workflow instance simultaneously.
2.  **Missing Observability Data**: Lifecycle timestamps (`completedAt`) were not being populated, hindering auditing and performance analysis.

## Decision
12→We will implement two stability enhancements:
13→1.  **Optimistic State Verification**: The engine will perform a "State Refresh" from the repository at the start of `executeNextStep`. If the workflow is already in a terminal state (`COMPLETED` or `FAILED`) in the database, the engine will immediately exit.
14→2.  **Mandatory Lifecycle Tracking**: All terminal state transitions for both `WorkflowExecution` and `StepExecution` must populate the `completedAt` timestamp with the current UTC time.
15→
16→## Changelog
17→
18→### 2025-12-31: Implementation of Optimistic Checks and Timestamps
19→*   **Description**: Implemented optimistic state check in `DurableWorkflowEngine` and added `completedAt` population logic for workflows and steps.
20→*   **Reason**: Bug fix and feature addition for concurrency safety and observability.
21→*   **Affected Components**: `DurableWorkflowEngine`, `WorkflowExecution`, `StepExecution`, `JdbcExecutionRepository`
22→*   **Associated Tests**: `execute_populatesCompletedAtOnSuccess`, `execute_populatesCompletedAtOnFailure` in `DurableWorkflowEngineTest`
23→*   **Potential Impact**: Improved auditability and safer multi-threaded execution.
24→
25→## Consequences
### Positive (Pros)
*   **Safety**: Reduces the likelihood of duplicate execution if the same workflow is triggered multiple times (though not a substitute for distributed locking in V2).
*   **Auditability**: Enables precise measurement of workflow and step durations.
*   **Correctness**: Ensures the in-memory state of the engine is synchronized with the source of truth (the database) before performing side effects.

### Negative (Cons)
*   **Overhead**: Adds an additional `SELECT` query at the beginning of every step execution.
*   **Complexity**: Requires careful management of timestamps across the engine logic.
