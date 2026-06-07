# Workflow Orchestrator – Roadmap

## v0 – Core Engine (DONE ✅)
- Deterministic execution
- In-memory state
- Linear and conditional transitions
- WorkflowContext support
- Complete JUnit test coverage
- No external dependencies


## v1 – Execution Management (NEXT)
Primary Goal: Make executions durable and controllable.

Planned Features:
- WorkflowExecution entity
- ExecutionId generation
- Execution status tracking
- ExecutionStateRepository interface
- In-memory execution persistence
- Step timeout support
- Retry policies (configurable)


## v2 – Advanced Flow Control
Primary Goal: Support real-world workflow patterns.

Planned Features:
- Parallel step execution
- Join / fork semantics
- Compensation steps
- Failure recovery strategies


## v3 – Platform Layer
Primary Goal: Make the engine consumable.

Planned Features:
- Workflow DSL or builder
- REST API
- Web-based UI
- Metrics and observability
