1. Purpose of V1
What V1 Is

V1 transforms the system from:

“A working workflow engine”
into
“A restart-safe, failure-aware, production-grade core”

What V1 Is NOT

Not UI-focused

Not cloud-scale

Not distributed

Not optimized for throughput

V1 prioritizes correctness, recoverability, and clarity.

2. V1 Goals (Non-Negotiable)

V1 must guarantee:

Execution State Durability

Workflow progress survives JVM restarts

Deterministic Resumption

No duplicate step execution

Explicit Failure Semantics

Failures are modeled, not hidden

Strong Observability

Execution history is inspectable

Backward-Compatible Core

V0 behavior remains correct

If any of these are not met, V1 is incomplete.

3. High-Level Architecture (V1)

┌─────────────────────────────┐
│        Application Layer     │
│  (CLI / API – later phases)  │
└──────────────▲──────────────┘
               │
┌──────────────┴──────────────┐
│       Workflow Engine        │
│  - Orchestration logic       │
│  - State transitions         │
│  - Retry coordination        │
└──────────────▲──────────────┘
               │
┌──────────────┴──────────────┐
│       Core Domain            │
│  - Workflow                  │
│  - Step                      │
│  - ExecutionState            │
│  - Transition rules          │
└──────────────▲──────────────┘
               │
┌──────────────┴──────────────┐
│   Infrastructure Adapters    │
│  - Persistence (H2/JDBC)     │
│  - Logging                   │
│  - Clock / Retry policies    │
└─────────────────────────────┘
Key Principle:
Core domain has zero dependencies on infrastructure.

4. Execution State Model (V1)
New Core Concepts Introduced
WorkflowExecution

Represents a single run of a workflow.

Fields (conceptual):

executionId

workflowId

status (RUNNING / COMPLETED / FAILED)

startedAt

completedAt

StepExecution

Represents execution of one step.

Fields:

stepId

status (PENDING / RUNNING / COMPLETED / FAILED)

attemptCount

lastError

startedAt

completedAt

Why This Matters

Enables restart-safe execution

Enables retries

Enables observability

Enables future parallelism

5. Persistence Architecture (Decision)
Decision

Use file-based relational persistence in V1.

Initial Implementation

H2 (file mode) or SQLite

JDBC (manual SQL)

No ORM in V1

Why Not JPA/Hibernate Yet

Adds abstraction noise

Obscures transaction boundaries

Harder to reason about recovery semantics

This is a deliberate tradeoff for clarity.

6. Engine Lifecycle (V1)
Startup

Load incomplete WorkflowExecutions

Reconstruct in-memory execution graph

Resume from last completed step

Execution

Steps executed one at a time (sequential)

State persisted before and after step execution

Retries applied on failure

Shutdown / Crash

No special handling needed

On restart, engine resumes from persisted state

7. Failure Handling Design
Failure Types

Step failure (exception)

Engine failure (crash)

Persistence failure

V1 Strategy

Step failures → retry based on policy

Retry exhaustion → workflow marked FAILED

Engine crash → recover on restart

Retry Policy (Pluggable)

Max retries

Backoff strategy

Retryable vs non-retryable errors

8. Determinism & Idempotency Rules

Step execution must be idempotent

Engine may retry any step

Engine guarantees:

A step marked COMPLETED is never re-executed

A RUNNING step may be re-attempted after crash

This mirrors real-world orchestration systems.

9. Observability (V1 Scope)
What Will Be Available

Structured logs

Execution timeline (stored in DB)

Step-level history

What Is Deferred

Metrics dashboards

Tracing systems

UI visualization

10. Testing Strategy (V1)
Test Layers

Core Unit Tests

Pure in-memory

Persistence Tests

H2/SQLite

Recovery Tests

Simulate crash → restart → resume

Non-Negotiable

All V0 tests must remain green.

11. Explicit Non-Goals for V1

To avoid scope creep, V1 will NOT include:
- Parallel step execution
- Distributed execution
- Message queues
- Cloud deployment
- UI frontend

These are V2+ concerns.

## 12. Related Documentation

For deeper dives into specific implementation details:
*   **[DATABASE_GUIDE.md](file:///c:/Users/BHARA/Desktop/workflow-orchestrator/docs/DATABASE_GUIDE.md)**: Detailed schema, H2 connection guide, and data flow visualization.
*   **[ENGINE_ANALYSIS.md](file:///c:/Users/BHARA/Desktop/workflow-orchestrator/docs/ENGINE_ANALYSIS.md)**: Deep dive into engine stability, concurrency risks, and technical debt.
## 15. V1.1 Enhancements (Completed 2026-01-16)

V1.1 introduced critical production-grade enhancements to the core engine:

- **Automated Startup Recovery**: Introduced [RecoveryManager](file:///c:/Users/BHARA/Desktop/workflow-orchestrator/src/main/java/com/bharatkrishna/workfloworchestrator/core/engine/recovery/RecoveryManager.java) which scans for `RUNNING` workflows on application boot and triggers resumption.
- **Workflow Registry**: Added [WorkflowRegistry](file:///c:/Users/BHARA/Desktop/workflow-orchestrator/src/main/java/com/bharatkrishna/workfloworchestrator/core/engine/registry/WorkflowRegistry.java) to provide the engine with the correct blueprints during recovery.
- **Transactional Atomicity**: Enhanced [JdbcExecutionRepository](file:///c:/Users/BHARA/Desktop/workflow-orchestrator/src/main/java/com/bharatkrishna/workfloworchestrator/infrastructure/persistence/JdbcExecutionRepository.java) with explicit transaction management (`setAutoCommit(false)`) to ensure state consistency.
- **Deterministic IDs**: Updated [WorkflowStep](file:///c:/Users/BHARA/Desktop/workflow-orchestrator/src/main/java/com/bharatkrishna/workfloworchestrator/core/model/WorkflowStep.java) to support user-defined IDs, crucial for reliable recovery and debugging.

---

12. V1 Execution Roadmap (Final Status)
Phase 1 — State Modeling: **COMPLETED**
Phase 2 — Persistence Layer: **COMPLETED** (Enhanced with Transactions in V1.1)
Phase 3 — Recovery Logic: **COMPLETED** (Automated in V1.1)
Phase 4 — Failure Semantics: **COMPLETED**
Phase 5 — Observability: **COMPLETED**
Phase 6 — Hardening: **COMPLETED**

13. Why This Architecture Is Interview-Ready

This V1 design demonstrates:

Clean architecture

Deterministic execution

Failure-aware design

Restart safety

Thoughtful tradeoffs

Production mindset

This is well above typical SDE1 projects and fully credible for SDE2/L4 discussions.

14. Future Evolution (Intentional)

V1 intentionally enables:

Redis-based state

Kafka-based triggers

REST / gRPC APIs

UI dashboards

Cloud-native scaling

Without rewriting the core.