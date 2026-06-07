# V3 Features

## 1. Directed Acyclic Graph (DAG) Workflows
The V3 engine supports defining workflows as a DAG, enabling complex execution patterns beyond simple linear sequences.

### Key Capabilities
- **Dependencies**: Steps can declare dependencies on other steps using `dependsOn`.
- **Branching**: A step can trigger multiple downstream steps, which execute in parallel (logically).
- **Joining**: A step can wait for multiple upstream steps to complete before executing (Diamond Pattern).
- **Cycle Detection**: The engine validates workflow definitions at registration time to prevent cycles.
- **Concurrent Execution**: Multiple steps can be in `RUNNING` state simultaneously, tracked via `active_step_ids`.

### Example
```java
WorkflowDefinition.builder()
    .id("MyDagWorkflow")
    .addStep(new WorkflowStep("StepA", "SimpleStep"))
    .addStep(new WorkflowStep("StepB", "SimpleStep", List.of("StepA")))
    .addStep(new WorkflowStep("StepC", "SimpleStep", List.of("StepA")))
    .addStep(new WorkflowStep("StepD", "SimpleStep", List.of("StepB", "StepC"))) // Diamond join
    .build();
```

## 2. Parallel Step Execution (Completed)
The V3 engine now supports true parallel execution of independent steps using a configurable thread pool.

### Capabilities
- **Thread Pool Execution**: Steps run asynchronously on separate threads using `java.util.concurrent.ExecutorService`.
- **Concurrency Control**: The engine limits the number of concurrent steps running per workflow execution (default: 5).
- **Non-Blocking Orchestration**: The engine submits tasks and returns immediately, allowing for high throughput.
- **Robust Failure Handling**: Step failures are captured and handled asynchronously, ensuring workflow state integrity.
- **Testability**: Supports injection of `SynchronousExecutor` for deterministic unit testing.

### How it works
1. **Detection**: The engine identifies all executable steps (steps whose dependencies are met).
2. **Submission**: It submits these steps to the thread pool up to the concurrency limit.
3. **Execution**: Steps run in parallel. Upon completion, they update their status and trigger a re-evaluation of the DAG.
4. **Synchronization**: The engine uses optimistic locking and transactional updates to ensure safe concurrent state modification.

## 3. ExecutionContext & State Management (V3.4 - Completed)

Workflow-level state and step result persistence for stateful workflow execution.

### Capabilities
- **ExecutionContext**: Domain model that captures workflow-level state (key-value pairs) and step results
- **Persistent State**: JDBC-based repository for H2/MySQL with automatic state tracking
- **Step Output Recording**: Automatic capture of step outputs for replay and auditing
- **Optimistic Locking**: Version field prevents concurrent state overwrites
- **Size Validation**: 10MB limit per context prevents memory issues
- **Backward Compatible**: Works seamlessly with Phase 1 workflows

### Key Components
- **ExecutionContext**: Mutable state model with immutable step results
- **ExecutionContextRepository**: Interface defining persistence contract
- **JdbcExecutionContextRepository**: JDBC implementation (H2/MySQL compatible)
- **Engine Integration**: DurableWorkflowEngine now manages context lifecycle

### Test Coverage
- **19 Unit Tests**: ExecutionContext domain model and repository operations
- **7 Integration Tests**: Engine + context lifecycle end-to-end
- **100% Phase 2 Feature Pass Rate** (26/26 tests)
- **96.4% Overall Compatibility** (81/84 Phase 1 tests)

See [PHASE2_COMPLETION_REPORT](../PHASE2_COMPLETION_REPORT.md) for detailed analysis.
