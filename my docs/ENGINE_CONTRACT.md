# Workflow Engine – Execution Contract

This document defines the **authoritative execution semantics** of the
Workflow Orchestrator.

Any implementation or extension MUST adhere to this contract.


## Public API Contract

WorkflowEngine exposes a single primary operation:

WorkflowExecutionResult execute(Workflow workflow, WorkflowContext context)


## Execution Algorithm (Authoritative)

1. Read startStepId from Workflow
2. Set currentStepId = startStepId
3. Initialize empty executedSteps list

4. While currentStepId is not null:
   a. Fetch Step from Workflow
   b. Execute Step via StepExecutor
   c. Record stepId in executedSteps
   d. If StepResult indicates FAILURE:
        - Mark execution FAILED
        - Stop execution
   e. Resolve nextStepId via TransitionResolver
   f. Set currentStepId = nextStepId

5. If execution ends without failure:
   - Mark execution COMPLETED

6. Return WorkflowExecutionResult containing:
   - Final execution status
   - Ordered list of executed steps


## Invariants
- Steps execute exactly once per visit
- Execution order is deterministic
- Transitions are resolved solely via StepResult
- WorkflowExecutionResult is the single source of truth


## Error Handling
- Step execution exceptions result in FAILURE
- No retries in v0
- No partial rollback in v0
