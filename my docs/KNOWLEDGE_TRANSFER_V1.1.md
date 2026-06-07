# V1.1 Core Enhancements: Stability & Recoverability

## Overview
The V1.1 update focuses on making the Workflow Orchestrator "production-ready" by ensuring it can automatically recover from system failures and maintain absolute data integrity during state transitions.

### Business Value
In a real-world enterprise environment, systems crash (power outages, server reboots, network blips). Without V1.1, a crash would leave "zombie" workflows that never finish. V1.1 ensures that **no workflow is ever forgotten**, and **no duplicate work is performed** upon restart.

---

## Key Technical Decisions

### 1. Automated Startup Recovery
*   **What**: A new `RecoveryManager` service.
*   **Analogy**: Think of it as a "Morning Roll Call." When the system wakes up, it checks the database for anyone who was still "working" (RUNNING) when the system went down last night and tells them to get back to work exactly where they left off.
*   **Implementation**: Scans the `workflow_executions` table for `RUNNING` status and triggers the engine's `resume()` logic.

### 2. The Workflow Registry
*   **What**: A central library of workflow blueprints (`WorkflowDefinition`).
*   **Why**: When recovering a workflow from the database, the system only has the "instance ID." It needs the original "blueprint" (the steps and transitions) to know what to do next. The Registry provides this mapping.
*   **Implementation**: A thread-safe `ConcurrentHashMap` that stores definitions by name.

### 3. Transactional Atomicity
*   **What**: Explicit JDBC transactions (`setAutoCommit(false)`).
*   **Analogy**: Like a bank transfer. You don't want the money to leave one account if it can't arrive in the other. Every state update now follows an "All or Nothing" rule.
*   **Implementation**: Enhanced `JdbcExecutionRepository` with `executeTransactional` wrappers to ensure database updates are atomic and reliable.

### 4. Deterministic Step IDs
*   **What**: Ability to set fixed IDs for workflow steps.
*   **Why**: Previously, IDs were random UUIDs generated at runtime. If the system restarted, the "Step ID" in the database might not match the new UUID in the fresh blueprint. Fixed IDs ensure the database and the code always speak the same language.

---

## How to use V1.1 as a Developer

1.  **Register your Workflows**: Before starting the engine, add your definitions to the `WorkflowRegistry`.
2.  **Initialize Recovery**: Call `recoveryManager.recoverAll()` during your application's bootstrap phase.
3.  **Trust the Repository**: You no longer need to worry about partial database writes; the repository handles the transactional complexity for you.

---

## Summary of Changes
| Component | Change | Impact |
| :--- | :--- | :--- |
| `RecoveryManager` | **New** | Auto-resumes workflows on startup. |
| `WorkflowRegistry` | **New** | Maps IDs to Blueprints for recovery. |
| `JdbcExecutionRepository` | **Enhanced** | Added Transactions for data safety. |
| `WorkflowStep` | **Enhanced** | Added support for fixed IDs. |
