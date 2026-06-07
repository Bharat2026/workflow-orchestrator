# ADR 004: Event-Based Observability

## Status
Accepted

## Context
Monitoring workflow execution is critical for operations. We need a way to track events without polluting the core engine logic with logging or metrics code.

## Decision
Implement an `ExecutionEventListener` interface.
- `DurableWorkflowEngine` broadcasts events (started, completed, failed, retry) to registered listeners.
- `LoggingExecutionListener` provides standard console output for events.
- Future listeners can implement metrics (Prometheus), tracing (Jaeger), or external notifications.

## Consequences
- **Pros**:
    - Separation of Concerns: Core engine logic remains clean.
    - Extensibility: Easy to add new observability sinks.
- **Cons**:
    - Overhead: Many listeners could slightly slow down execution.
    - Error Propagation: Need to ensure listener failures don't crash the engine.
    - Complexity: Async vs Sync event processing needs to be considered (currently Sync).
