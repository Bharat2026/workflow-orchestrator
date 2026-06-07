# Workflow Orchestrator – Project Context(v0)

## What This Project Is
This project is a lightweight, in-memory **Workflow Orchestration Engine**.
It executes declaratively defined workflows consisting of steps and transitions
in a deterministic and test-driven manner.

The engine is inspired by the core ideas behind systems like Temporal, Camunda,
and Netflix Conductor, but is intentionally minimal and framework-agnostic.

This is NOT:
- A business workflow implementation
- A scheduler or cron system
- A task queue
- A batch processing framework

This IS:
- A core orchestration engine
- Deterministic and testable
- Designed for extensibility via versioned evolution


## Current Version
**v0 – Core Engine (COMPLETE)**

Status:
- Architecture finalized
- All core JUnit tests passing
- Behavior considered stable and frozen


## Core Responsibilities
- Execute workflow steps sequentially
- Resolve transitions based on step outcomes
- Maintain execution context
- Produce a final execution result


## Key Design Principles
- Clear separation of concerns
- Orchestration over execution
- Declarative workflow definitions
- Explicit execution state
- No hidden side effects


## What Must NOT Be Done
- Do not add async behavior in v0
- Do not add persistence in v0
- Do not modify execution semantics without versioning
- Do not bypass the WorkflowEngine contract


## What Comes Next
Development should continue by extending the system in **v1**, without breaking
or modifying v0 behavior or tests.
