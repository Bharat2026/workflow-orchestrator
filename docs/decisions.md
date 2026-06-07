# Architectural Decisions Log

## 1. Core Architecture
- **Decision:** Split the project into multi-module Maven project.
- **Modules:**
  - `workflow-engine`: Core logic (pure Java, no Spring dependencies).
  - `workflow-runtime`: Runtime services (persistence, execution management).
  - `workflow-api`: REST API definition.
  - `workflow-app`: Spring Boot application wiring everything together.
- **Rationale:** Separation of concerns. The core engine remains lightweight and testable without framework overhead.

## 2. Persistence Layer
- **Decision:** Use JDBC with H2 (embedded) for V1/V2, abstracting via `ExecutionRepository` interface.
- **Schema:**
  - `workflow_executions`: Stores workflow state, status, and optimistic locking version.
  - `step_executions`: Stores individual step results, inputs/outputs, and retry counts.
  - `dead_letter_steps`: Stores permanently failed steps for manual inspection/replay.
  - `execution_audit_log`: Stores immutable history of events.
- **Rationale:** Simple, relational model fits workflow state well. Interface allows swapping implementation (e.g., PostgreSQL) later.

## 3. Concurrency Control
- **Decision:** Optimistic Locking using `entity_version` column.
- **Mechanism:** All updates to `workflow_executions` must match the version read. If version mismatch, the transaction fails and retries.
- **Worker Locking:** Workers claim tasks via `pollAndLockNextExecution` which sets `locked_by` and `lock_expiration` atomically.
- **Rationale:** Prevents "lost updates" and ensures only one worker processes an execution at a time.

## 4. Error Handling & Retries (V2)
- **Decision:** Implement configurable retry policies and Dead Letter Queue (DLQ).
- **Retry Policies:**
  - `FixedIntervalRetryPolicy`: Simple constant delay.
  - `ExponentialBackoffRetryPolicy`: Increasing delay with multiplier.
  - Configured via `WorkflowProperties` (Global) or Step Config (Specific).
- **DLQ:** Steps exceeding max retries are moved to `dead_letter_steps` table. Workflow is marked FAILED.
- **Rationale:** Transient failures (network blips) should self-heal. Permanent failures (bad data) must be isolated to prevent queue blockage.

## 5. Extensibility (V2)
- **Decision:** Use `CompositeStepExecutor` for pluggable step types.
- **Mechanism:** `StepType` is a String. Executors are registered in a map. The composite executor delegates based on type.
- **Rationale:** Allows adding new step types (e.g., "HTTP", "KAFKA") without modifying core engine logic.

## 6. Timeouts (V2)
- **Decision:** Implement Step Timeouts via `TimeoutStepExecutor` decorator.
- **Mechanism:** Wraps the actual execution in a `CompletableFuture` with a timeout.
- **Rationale:** Prevents stuck threads if a step (e.g., external API call) hangs indefinitely.

## 7. Testing Strategy
- **Decision:** Use `WebTestClient` for integration tests.
- **Rationale:** Standard for Spring Boot 4.x/5.x. Replaced deprecated `TestRestTemplate`.
- **Unit Tests:** JUnit 5 for core logic.
- **ArchUnit:** Enforces layer boundaries (e.g., Engine cannot depend on Spring).

## 8. V3 Implementation Strategy — Dependency-First Approach (March 2026)

### Background
While the published V3 roadmap lists features in order (DAG, Parallel, Conditional, etc.), structural analysis revealed hidden dependencies that require a reordered approach.

### Critical Discovery: Execution Context Is the Keystone

**Problem Statement:**
- DAG and Parallel execution are 80% complete but **not validated at scale**
- Step outputs exist but there's **no formal shared workflow context**
- Conditional branching cannot work without context to evaluate conditions
- Event-driven workflows cannot pass payloads without context
- Without formalization, each new feature requires ad-hoc data passing

**Decision:**
Implement V3 features in **dependency order**, not announcement order:

1. **Week 1**: Validate DAG + Parallel (hardening not new features)
2. **Week 2**: Build **Execution Context** (foundation for everything else)
3. **Week 3**: Plugin System + Conditional Branching (now possible with context)
4. **Week 4+**: Event-driven, Cron, Scaling (all depend on solid context)

### Why This Order Matters

| Feature | Depends On | Breaks Without |
|---------|-----------|-----------------|
| Conditional Branching | Execution Context | Can't evaluate conditions against data |
| Event-Driven | Execution Context | Events carry payloads (data) |
| Parallel Joins | Execution Context | Steps can't exchange output data |
| Plugin System | — | Decouples step logic (enables specialization) |
| Multi-Tenancy | — | Can add anytime (orthogonal concern) |

### Execution Context Design

```java
class WorkflowContext {
  Map<String, Object> state;          // Shared mutable state (e.g., order details)
  Map<String, Object> stepResults;    // Per-step outputs (immutable view)
  Map<String, Instant> timestamps;    // When each step completed
  long version;                        // Optimistic versioning
}
```

**Persistence**: New `workflow_context` table stores JSON serialized context. This enables:
- Steps to read/write shared state
- Conditional branching to evaluate context
- Event handlers to access payloads
- Complete workflow auditing (all state transitions recorded)

### Status
- ✅ Decision approved at Phase Planning
- 🔄 Implementation begins Week 1 (Phase 1: Validation)
- 📋 See `V3_IMPLEMENTATION_STRATEGY.md` and `V3_DEPENDENCY_MAP.md` for detailed timelines

### Trade-offs
- **Pro**: Prevents rework. Each feature builds on solid foundation.
- **Pro**: Enables clear feature dependencies and risk reduction.
- **Con**: Takes 1-2 weeks before new features appear (due to foundation work).

### Reference Documents
- `V3_IMPLEMENTATION_STRATEGY.md` — Detailed 6-week roadmap with effort estimates
- `V3_DEPENDENCY_MAP.md` — Visual dependency graph and quick reference
- `V3/Roadmap.md` — Original published feature roadmap (phasing adjusted per this decision)

## 9. DAG Execution Model (V3)
- **Decision:** Use an adjacency list representation within `WorkflowDefinition` and runtime dependency resolution via `DagHelper`.
- **Mechanism:**
  - Steps define explicit `dependsOn` lists.
  - `DagHelper` computes `executableSteps` by checking if all dependencies are `COMPLETED`.
  - `WorkflowExecution` maintains `active_step_ids` to track multiple concurrent steps.
  - Diamond dependency resolution ensures join steps only execute when *all* parents succeed.
- **Rationale:** Enables complex workflows (branching, parallel processing) while maintaining determinism and restartability.

## 10. Parallel Step Execution (V3)
- **Decision:** Use `java.util.concurrent.ExecutorService` for asynchronous step execution.
- **Mechanism:**
  - `DurableWorkflowEngine` maintains a thread pool (configurable, default cached/fixed).
  - `executeNextStep` submits tasks to the executor and returns immediately (non-blocking orchestration tick).
  - Step completion updates state transactionally and triggers subsequent DAG evaluation.
  - **Testing:** Unit tests inject a `SynchronousExecutor` to force deterministic, sequential execution for verification.
- **Rationale:** 
  - Allows independent steps in a DAG to run simultaneously, improving overall workflow latency.
  - Decouples the "orchestrator" thread from the "worker" threads.
  - Enables future scalability where workers could be distributed across nodes (by replacing local executor with a task queue).
