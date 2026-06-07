# ADR 003: Retry Policy Design

## Status
Accepted

## Context
Distributed systems are prone to transient failures. V1 needs a way to handle step failures gracefully instead of immediately failing the entire workflow.

## Decision
10→Introduce a pluggable `RetryPolicy` interface.
11→- `FixedIntervalRetryPolicy`: Simple constant delay retries.
12→- `ExponentialBackoffRetryPolicy`: Increasing delay to prevent overloading downstream systems.
13→The `DurableWorkflowEngine` uses this policy to schedule retries by setting a `retryAt` timestamp on the `StepExecution`.
14→
15→## Changelog
16→
17→### 2025-12-31: Retryable Error Classification
18→*   **Description**: Enhanced `RetryPolicy` implementations to support `retryableErrors` pattern matching.
19→*   **Reason**: Feature addition to differentiate between transient (retryable) and permanent (non-retryable) failures.
20→*   **Affected Components**: `RetryPolicy`, `FixedIntervalRetryPolicy`, `ExponentialBackoffRetryPolicy`, `DurableWorkflowEngine`
21→*   **Associated Tests**: `execute_respectsNonRetryableErrors` in `DurableWorkflowEngineTest`
22→*   **Potential Impact**: Prevents wasted retry attempts for critical/terminal errors, leading to faster failure detection.
23→
24→## Consequences
- **Pros**:
    - Resilience: Transient errors are handled automatically.
    - Flexibility: Different workflows or steps can have different retry strategies.
- **Cons**:
    - Delayed Completion: Retries naturally increase the total time for workflow execution.
    - Complexity: Need to manage retry state (attempt count, retry timestamps) in persistence.
