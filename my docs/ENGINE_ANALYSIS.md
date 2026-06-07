# Core Engine Deep Analysis - V1

## Overview
This document analyzes the `DurableWorkflowEngine` and `JdbcExecutionRepository` for fundamental flaws, stability gaps, and reliability issues.

## Findings

### 1. Atomicity & Consistency Gaps
- **Issue**: State transitions involve multiple repository calls (e.g., updating Step state and then Workflow state).
- **Risk**: A crash between these calls leads to inconsistent state in the database.
- **Example**: Step is marked COMPLETED, but the Workflow is not updated to point to the next step.

### 2. Concurrency Control
- **Issue**: No locking mechanism (pessimistic or optimistic) exists for `WorkflowExecution`.
- **Risk**: Multiple threads/nodes could execute the same workflow instance simultaneously, leading to duplicate step executions or state corruption.

### 3. Resource Management
- **Issue**: `JdbcExecutionRepository` opens and closes a new `DriverManager` connection for every single operation.
- **Risk**: High overhead and potential connection exhaustion under load.
- **Recommendation**: Introduce a connection pool (e.g., HikariCP) in V2. For V1, ensure connections are closed properly (already handled via try-with-resources).

### 4. Missing Lifecycle Data
- **Issue**: `completedAt` timestamps are defined in models but never populated by the engine.
- **Risk**: Difficult to measure workflow/step duration or audit performance.

### 5. Error Handling & Recovery
- **Issue**: Repository exceptions are wrapped in `RuntimeException`, which propagates up and terminates the thread.
- **Risk**: No clear recovery path for transient database errors.

## Stability Action Plan (Immediate Fixes)
1.  **Populate Lifecycle Data**: Update engine to set `completedAt` for both workflows and steps.
2.  **Optimistic State Check**: Enhance `executeNextStep` to double-check status before starting a step to prevent redundant executions.
3.  **Refine Step History Fetching**: Optimize step history retrieval to focus on the current step.
