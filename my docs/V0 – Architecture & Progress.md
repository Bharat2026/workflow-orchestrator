# Workflow Orchestrator – v0 Architecture & Progress Document

## 1. Purpose of this Document

This document is the **single source of truth** for the current state of the Workflow Orchestrator project (v0).
It exists so that:

* Any developer or AI agent can understand the system **without assumptions**
* Future code changes remain aligned with the original design intent
* The core engine can be validated, frozen, and safely extended

This document must be updated whenever architectural decisions change.

---

## 2. Project Goal (Long-Term)

Build a **generic, extensible workflow orchestration engine** similar in spirit to:

* Temporal (conceptually)
* AWS Step Functions (simplified)
* Camunda (lightweight core)

The engine should:

* Execute workflows step-by-step
* Support transitions between steps
* Be extensible for branching, conditions, retries, async execution
* Be framework-agnostic (plain Java core)

v0 focuses on **correctness, clarity, and separation of concerns**, not features.

---

## 3. v0 Scope (What Is Implemented)

### Included

* Linear workflow execution
* Step execution abstraction
* Transition resolution abstraction
* Workflow validation before execution
* In-memory workflow instance
* Maven-based build & execution

### Explicitly NOT Included (Yet)

* Async execution
* Persistence
* Conditional branching logic
* Parallel steps
* Retries / compensation
* Spring / framework integration

---

## 4. High-Level Architecture

```
core/
 ├── engine/
 │   ├── WorkflowEngine            (orchestrates execution)
 │   ├── StepExecutor              (executes a single step)
 │   ├── TransitionResolver        (decides next step)
 │   ├── impl/
 │   │   ├── SimpleWorkflowEngine
 │   │   ├── SimpleStepExecutor
 │   │   ├── SimpleTransitionResolver
 │   └── validation/
 │       └── WorkflowValidator
 ├── model/
 │   ├── WorkflowDefinition        (static workflow structure)
 │   ├── WorkflowInstance          (runtime state)
 │   ├── WorkflowStep              (step metadata)
 │   ├── StepTransition            (edge between steps)
 │   └── enums/
 │       ├── WorkflowStatus
 │       ├── ExecutionStatus
 │       └── StepType
 └── runner/
     └── WorkflowRunner             (demo / manual test entry point)
```

---

## 5. Core Design Principles (v0 Invariants)

These **must not be violated** in future changes:

1. **Engine does not contain business logic**
   It only coordinates execution.

2. **Execution, transition, and validation are separate concerns**

   * StepExecutor executes
   * TransitionResolver decides next step
   * WorkflowValidator validates structure

3. **WorkflowDefinition is immutable at runtime**
   Only WorkflowInstance mutates.

4. **No framework dependencies in core**
   Pure Java.

5. **No direct step-to-step navigation inside StepExecutor**

---

## 6. Component Responsibilities

### 6.1 WorkflowEngine (Interface)

* Entry point for execution
* Starts a workflow
* Advances workflow until completion

Implemented by: `SimpleWorkflowEngine`

---

### 6.2 SimpleWorkflowEngine

Responsibilities:

* Validate workflow definition before execution
* Create and manage WorkflowInstance
* Execute current step via StepExecutor
* Resolve next step via TransitionResolver
* Update workflow status

Non-responsibilities:

* Does NOT execute step logic directly
* Does NOT decide transitions

---

### 6.3 StepExecutor / SimpleStepExecutor

Responsibilities:

* Perform the action associated with a step
* Return execution result/status

v0 Implementation:

* Simple placeholder execution (no side effects)

---

### 6.4 TransitionResolver / SimpleTransitionResolver

Responsibilities:

* Given current step + instance, decide next step ID

v0 Implementation:

* Linear transition resolution

---

### 6.5 WorkflowValidator

Responsibilities:

* Ensure workflow definition is structurally valid
* Validate:

  * Steps exist
  * Transitions point to valid steps
  * Start step is present

Validator runs **before execution starts**.

---

## 7. Model Layer

### WorkflowDefinition

* Static structure of a workflow
* Contains:

  * Steps
  * Transitions
  * Start step ID

### WorkflowInstance

* Runtime representation
* Tracks:

  * Current step
  * Execution status
  * Workflow status

### WorkflowStep

* Step metadata (ID, name, type)

### StepTransition

* Directed edge from one step to another

---

## 8. Execution Flow (v0)

1. Runner creates WorkflowDefinition
2. WorkflowEngine.start(definition)
3. Validator validates definition
4. WorkflowInstance created
5. Engine loop:

   * Execute current step
   * Resolve next step
   * Update instance
6. Workflow completes

---

## 9. Current Known Cleanups (Planned)

These are **intentional and pending**, not bugs:

1. **Status Enum Simplification**

   * ExecutionStatus vs WorkflowStatus overlap
   * Will be unified in next cleanup

2. **JUnit Test Coverage**

   * Current validation is via runner
   * Proper automated tests to be added

---

## 10. How to Run (Correct Way)

### Build

```bash
mvn clean compile
```

### Run Demo

```bash
mvn exec:java -Dexec.mainClass=com.bharatkrishna.workfloworchestrator.core.runner.WorkflowRunner
```

### Run Tests

```bash
mvn test
```

❌ Do NOT run using `javac` directly.

---

## 11. v0 Status

✅ Architecture: Stable
✅ Build: Passing
✅ Runtime Execution: Verified
🟡 Cleanup: Pending
🟡 Tests: Pending

---

## 12. Next Phase

* Lock v0 engine
* Add automated JUnit tests
* Perform controlled refactor (status cleanup)
* Tag v0
* Move to v1 features

---

**This document defines reality.**
All future work must align with it.

---

## 13. v0 Completion Summary

Status: v0 (Engine + Tests) — IMPLEMENTED & VERIFIED

- What was implemented for V0:
   - Core engine (`SimpleWorkflowEngine`, `StepExecutor`, `TransitionResolver`, `WorkflowValidator`) implemented as a modular monolith.
   - Workflow model objects (`WorkflowDefinition`, `WorkflowInstance`, `WorkflowStep`, `StepTransition`, enums).
   - Validation added: workflow must contain steps and a valid `startStepId`.
   - Transition resolution corrected to use definition-level transitions.
   - Conditional transition support (v0 semantics): `TransitionCondition.ALWAYS` / `NEVER` with resolver honoring `ALWAYS`.
   - In-memory step execution logs added to `WorkflowInstance` and recorded by `SimpleStepExecutor`.
   - Three JUnit tests added and passing: linear execution, transition-logic (conditional skip), completion-status.
   - Small refactors for code clarity (replaced fully-qualified type names with imports).

- What remains (recommended, non-blocking for v0):
   - Add `fromStepId` existence check to `WorkflowValidator` (prevent invalid transitions referencing missing from-steps).
   - Add a unit test asserting "each step executes exactly once" by counting per-step logs.
   - Introduce persistence interfaces and resume/recovery tests in v1 (out of scope for v0).

Conclusion: The V0 architecture is implemented and validated against the intended correctness-focused goals. The engine core and tests are complete for V0; remaining items are small cleanups and v1 planning.
