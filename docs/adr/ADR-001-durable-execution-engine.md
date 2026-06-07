# ADR 001: Durable Execution Engine

## Status
Accepted

## Context
The initial V0 implementation of the Workflow Orchestrator utilized a volatile, in-memory state management system. This architectural choice made the system susceptible to total data loss upon process termination, crash, or planned restarts. For an enterprise-grade SaaS product, execution state must be durable, recoverable, and auditable across process lifecycles.

## Decision
10→We will implement a `DurableWorkflowEngine` that utilizes an external `ExecutionRepository` for state persistence. The engine will follow a "Check-and-Commit" pattern at every critical execution milestone.
11→
12→## Changelog
13→
14→### 2025-12-31: Crash Recovery and Resume Hardening
15→*   **Description**: Validated and documented the `resume()` mechanism for crash recovery.
16→*   **Reason**: Feature verification and alignment with ARCHITECTURE_V1.md.
17→*   **Affected Components**: `DurableWorkflowEngine`
18→*   **Associated Tests**: `resume_recoversExecutionFromLastPersistedStep` in `DurableWorkflowEngineTest`
19→*   **Potential Impact**: Ensures engine can safely recover workflows after process restarts.
20→
21→### Technical Implementation Details
1.  **State Persistence Milestones**:
    *   **Workflow Initialization**: Persist `WorkflowExecution` in `CREATED` state.
    *   **Step Pre-Execution**: Increment `attemptCount` and set status to `RUNNING` for the `StepExecution` before invoking the `StepExecutor`.
    *   **Step Post-Execution**: Upon success, update `StepExecution` to `COMPLETED` and resolve the next `stepId`.
    *   **Finalization**: Update `WorkflowExecution` status to `COMPLETED` or `FAILED` based on terminal step resolution or unrecoverable errors.
2.  **Recovery Mechanism**: The engine provides a `resume()` method that reconstructs the workflow state from the repository and continues execution from the last persisted `currentStepId`.

## Consequences
### Positive (Pros)
*   **High Reliability**: Critical for long-running workflows that might span hours or days.
*   **Auditability**: Provides a full historical trail of every step attempt, timing, and error log.
*   **Scalability Foundation**: Decoupling execution state from the compute node allows for future horizontal scaling.

### Negative (Cons)
*   **Increased Latency**: Each state transition now incurs a synchronous database write (I/O overhead).
*   **Partial State Risk**: Without global transactions across the DB and step execution, there is a risk of "zombie" executions if the process crashes between step completion and DB update (mitigated by idempotency requirements in V2).
*   **Persistence Complexity**: Requires robust error handling for database unavailability during workflow execution.
