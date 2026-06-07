# V2 Scope Recommendations (Roadmap)

This document outlines the roadmap for the **Version 2 (V2)** architecture of the Workflow Orchestrator. The focus shifts from the synchronous, in-memory execution of V1 to a distributed, scalable, and resilient system suitable for high-throughput production environments.

## 1. Asynchronous Execution Model (Poller/Worker)

*   **Description**: Decouple step submission from execution.
    *   **Poller/Worker Pattern**: The `WorkflowRunner` pushes tasks to a queue (e.g., internal queue or Redis).
    *   **Workers**: Separate threads (or microservices) pick up tasks, execute them, and update the state.
*   **Impact/Benefit**:
    *   **Massive Throughput**: Long-running steps won't block the engine.
    *   **Scalability**: Allows scaling workers independently of the orchestrator.
*   **Status**: **Implemented**
    *   **Details**: Implemented `WorkflowPoller` with database-backed locking (Competing Consumers pattern).
    *   **Hardening**: Added Safe Polling, Double-Pick Avoidance, Crash Handling (Lock Expiration), and Graceful Shutdown.
    *   **Long-Running Steps**: Supported via Heartbeat mechanism (lock renewal) and `IN_PROGRESS` status.
    *   **Timeouts**: Added execution timeout handling to fail workflows that run too long.
*   **Reasoning**: Essential for non-blocking I/O and horizontal scaling.

## 2. Distributed Leader Election

*   **Description**: Ensure only one orchestrator instance polls/schedules workflows at a time to prevent race conditions and duplicate work, or partition the work.
*   **Impact/Benefit**:
    *   **High Availability**: Run multiple replicas of the orchestrator safely.
    *   **Consistency**: Prevents "split-brain" scenarios where two nodes try to advance the same workflow.
*   **Status**: **Proposed (V3)**
*   **Reasoning**: Critical for deploying in a clustered environment (e.g., Kubernetes).

## 3. API for Operational Control (DLQ Management)

*   **Description**: Expose APIs to manage failed workflows and Dead Letter Queues (DLQ).
    *   **DLQ Replay**: Retry a failed step after manual intervention.
    *   **Workflow Control**: Cancel, Pause, Resume workflows via API.
*   **Impact/Benefit**:
    *   **Observability**: See exactly what failed and why.
    *   **Recoverability**: Fix data issues and retry without restarting the entire workflow.
*   **Status**: **Implemented**
    *   **Workflow Control**: `Pause`, `Resume`, `Cancel` APIs are implemented.
    *   **DLQ**: `DLQService` and `DLQController` fully implemented, including Replay API.
*   **Reasoning**: Completes the "Production Safety" loop, allowing operators to fix failures.

## 4. Error Handling & Retries

*   **Description**: Configurable retry policies for transient failures.
    *   **Policies**: Fixed Interval, Exponential Backoff.
    *   **Configuration**: Global defaults or step-specific overrides.
*   **Impact/Benefit**:
    *   **Resilience**: Automatically recovers from temporary network glitches.
    *   **Stability**: Prevents transient errors from failing the entire workflow.
*   **Status**: **Implemented**
    *   **Details**: Added `RetryPolicy` interface with `FixedInterval` and `ExponentialBackoff` implementations. Configurable via `WorkflowProperties`.
*   **Reasoning**: Essential for robust distributed systems.

## 5. Extensibility (Pluggable Step Types)

*   **Description**: Allow adding new step types without modifying the core engine.
*   **Impact/Benefit**:
    *   **Flexibility**: Easily add support for HTTP, Kafka, Database, etc.
    *   **Maintainability**: Decouples step logic from orchestration logic.
*   **Status**: **Implemented**
    *   **Details**: Implemented `CompositeStepExecutor` to delegate execution based on step type.
*   **Reasoning**: Enables the engine to grow with business needs.

## 6. Advanced Workflow Patterns (Parallel/Branching)

*   **Description**: Support complex control flow patterns beyond simple sequences.
    *   **Parallel Execution (Fork/Join)**: Run multiple steps concurrently and wait for all to finish.
    *   **Conditional Branching**: `Switch/Case` logic based on step output.
*   **Impact/Benefit**:
    *   **Expressiveness**: Model real-world business processes (e.g., "Email User AND Update DB" simultaneously).
    *   **Efficiency**: Reduce total workflow duration by parallelizing independent tasks.
*   **Status**: **Planned (V3)**
*   **Reasoning**: Required for complex business logic.

## 7. Sub-Workflows (Composition)

*   **Description**: Allow a step to trigger another workflow definition as a child process.
*   **Impact/Benefit**:
    *   **Reusability**: Define a "Send Email" workflow once and use it in 10 parent workflows.
    *   **Modularity**: Break down massive monolith workflows into manageable components.
*   **Status**: **Planned (V3)**
*   **Reasoning**: Promotes clean architecture and code reuse.

## 8. Event-Driven Triggers (Webhooks)

*   **Description**: Allow workflows to pause and wait for an external event (e.g., "Wait for User Approval" via webhook).
*   **Impact/Benefit**:
    *   **Interactivity**: Support long-running human-in-the-loop processes.
    *   **Integration**: React to events from third-party systems (Stripe, Slack, etc.).
*   **Status**: **Planned (V3)**
*   **Reasoning**: Enables "Human-in-the-Loop" and reactive workflows.

## 9. Configuration Management

*   **Description**: Externalize worker and system settings to `application.properties` or environment variables.
    *   **Settings**: Poll interval, thread count, lock duration, etc.
*   **Impact/Benefit**:
    *   **Flexibility**: Change behavior without code changes/recompilation.
    *   **Environment Parity**: Different settings for Dev/Test/Prod.
*   **Status**: **Implemented**
    *   **Details**: Moved hardcoded values to `application.properties`.
    *   **API**: Exposed via `GET /api/config`.
*   **Reasoning**: Essential for operational flexibility.

## 10. Observability (Critical for Production)

*   **Description**: Enhanced visibility into worker status, execution history, and system performance.
    *   **Structured Logging**: Use structured logs (MDC) to trace executions across components.
    *   **Execution Audit Trail**: Detailed history of every workflow and step execution.
    *   **Step-Level Logs**: Granular logging of step inputs, outputs, and state changes.
    *   **Metrics**: Real-time metrics for success/failure rates, execution times, and retry counts.
*   **Impact/Benefit**:
    *   **Monitoring**: Track active workers, locked executions, and processing times.
    *   **Debugging**: Identify stuck workers or bottlenecks.
    *   **Reliability**: Detect issues before they become outages.
*   **Status**: **Implemented**
    *   **Structured Logging**: Implemented `LoggingExecutionListener` with SLF4J MDC.
    *   **Audit Trail**: Implemented `AuditExecutionListener` and `execution_audit_log` table in DB.
    *   **Metrics**: Implemented `MetricsExecutionListener` with Micrometer integration.
*   **Reasoning**: Crucial for maintaining health of the distributed system.

## 11. Operational Enhancements (Beyond V2 Scope)

*   **Description**: Advanced features for long-term maintenance and enterprise readiness.
    *   **DLQ Retention Policies**: Automatically cleanup old DLQ entries (e.g., > 30 days) to prevent table bloat.
    *   **Error Categorization**: Add `error_type` (TRANSIENT, PERMANENT, BUSINESS) to DLQ entries for better filtering and automated handling.
    *   **Batch Replay**: API to replay multiple DLQ entries at once (e.g., `POST /api/dlq/replay?errorType=NETWORK_TIMEOUT`).
    *   **Alerting Integration**: Webhooks or metrics (Prometheus) to alert when DLQ size exceeds a threshold.
    *   **UI Dashboard**: A visual interface to view workflow states and manage DLQ entries, replacing raw API calls.
*   **Status**: **Planned (V3/Future)**
