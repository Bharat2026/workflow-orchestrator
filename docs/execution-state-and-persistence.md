1️⃣ Goals of Persistence Layer

The persistence layer must:

Survive crashes and restarts

Allow execution to resume

Enable observability & debugging

Maintain consistency

Be simple enough for solo development

We optimize for correctness over scale.

2️⃣ Core Persistence Principles
1. State Is the Source of Truth

In-memory state is disposable

Database state is authoritative

2. Every State Transition Is Persisted

No “implicit” transitions

No hidden in-memory progress

3. Idempotent Writes

Safe to reapply operations

Supports retries & recovery

3️⃣ Core Tables (Relational Model)
3.1 Workflow Definitions
workflows
---------
id (PK)
name
description
version
definition_json
created_at
updated_at


Purpose:

Store DAG definition

Support versioning

3.2 Workflow Executions
workflow_executions
-------------------
id (PK)
workflow_id (FK)
status (PENDING/RUNNING/SUCCESS/FAILED)
triggered_by
started_at
finished_at
created_at
updated_at


Purpose:

One row = one execution

Primary execution lifecycle tracking

3.3 Node Executions
node_executions
---------------
id (PK)
execution_id (FK)
node_id
status (NOT_STARTED/RUNNING/SUCCESS/FAILED/RETRYING)
attempt_count
input_payload
output_payload
error_message
started_at
finished_at
created_at
updated_at


Purpose:

Fine-grained execution tracking

Enables retries, debugging, observability

3.4 Execution Logs (Optional but Strong)
execution_logs
--------------
id (PK)
execution_id
node_execution_id
level (INFO/ERROR)
message
timestamp


Purpose:

Debugging

Interviewers love this table

4️⃣ Execution State Transitions (Explicit)
Workflow Execution States
PENDING → RUNNING → SUCCESS
                   → FAILED

Node Execution States
NOT_STARTED
→ RUNNING
→ SUCCESS

→ FAILED → RETRYING → RUNNING
→ FAILED (final)


Each transition:

Happens in code

Is persisted immediately

5️⃣ Resume & Recovery Strategy
On Engine Startup:

Query executions where status = RUNNING

Load node states

Rebuild READY_QUEUE

Resume execution safely

Why this works:

State is authoritative

Execution logic is deterministic

This is production-grade behavior.

6️⃣ Transaction Boundaries (Very Important)

Each node execution:

Runs inside a transaction boundary

State update happens after execution

Retry decisions persisted explicitly

This avoids:

Half-executed nodes

Corrupt execution state

7️⃣ Why Relational DB Is the Right Choice (v0)

Clear schema

Strong consistency

Easy querying

Free options available (Postgres / H2 / SQLite)

Interview explanation:

“Relational DB fits state-machine-driven systems very well.”

Correct answer.

8️⃣ Cost & Hosting (Reconfirming Constraints)

✅ Free tier compatible
✅ Local dev on Windows
✅ No paid infra
✅ Docker-friendly
✅ Cloud deployable later

We are still 100% within your original constraints.

9️⃣ Future Evolution (Design, Not Build)

Move execution logs to external system

Introduce event sourcing

Add queue-based workers

Partition executions by workflow

Mentioning this shows foresight.

11️⃣ Idempotency (Huge Interview Topic)

**Status: Implemented (Phase 2.3)**

Problem:

Node might execute twice due to retry or crash

Solution:

1.  **Workflow Level**: `idempotencyKey` on `WorkflowExecution` prevents duplicate triggers.
2.  **Step Level**: `executeNextStep` checks if step is `COMPLETED` before running.

Before executing:

Check if already SUCCESS → skip

This guarantees exactly-once processing semantics.