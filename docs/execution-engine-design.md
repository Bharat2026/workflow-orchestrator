What Is the Execution Engine?

At a high level:

The Execution Engine takes a workflow definition (DAG) and reliably executes it node-by-node, handling state, failures, retries, and observability.

In interview terms:

Deterministic execution

Fault-tolerant

Observable

Extensible

Idempotent

2️⃣ Core Responsibilities (Must Be Clear in Your Head)

The engine must:

Interpret workflow definition (nodes + edges)

Maintain execution state

Decide what node to run next

Execute node logic

Handle failures & retries

Persist progress

Resume execution safely

Produce logs & metrics

If any of these are missing → interviewer red flag.

3️⃣ Key Design Decision (Very Important)
v0 Strategy: Centralized Orchestrator + Stateless Workers

Why?

Simple to build solo

Easy to reason about

Interview-friendly

Evolves naturally into distributed model later

You explicitly say:

“We start centralized for correctness, then scale horizontally.”

That sentence alone scores points.

4️⃣ Core Execution Concepts (Mental Model)
Execution is a State Machine

Each workflow execution moves through states:

PENDING
→ RUNNING
→ (SUCCESS | FAILED | PARTIAL_FAILURE)

Each node execution also has states:

NOT_STARTED
→ RUNNING
→ SUCCESS
→ FAILED
→ RETRYING

This is not optional — this is foundational.

5️⃣ Core Data Structures (In-Memory View)
ExecutionContext

- executionId
- workflowId
- currentState
- nodeStates (map)
- inputData
- outputData
- retryCounts
- startedAt
- updatedAt

This context is persisted after every meaningful step

NodeExecutionContext
NodeExecutionContext
- nodeId
- status
- attempts
- lastError
- startedAt
- finishedAt
- input
- output

6️⃣ Execution Flow (Step-by-Step)

This is the most important flow to memorize and internalize.

Step 1: Trigger Execution

API /execute called

Create Execution record in DB (status = PENDING)

Load workflow DAG

Validate DAG (no cycles, valid start nodes)

Step 2: Identify Start Nodes

Start nodes = nodes with no incoming edges

READY_QUEUE = all start nodes

Step 3: Execution Loop (Core Loop)

Pseudo logic (conceptual):

while READY_QUEUE not empty:
    node = READY_QUEUE.pop()
    execute(node)
    
    if success:
        mark node SUCCESS
        push dependent nodes if all parents SUCCESS
    else:
        handle failure


This loop is the engine.

7️⃣ Node Execution Strategy

Each node is executed via a NodeExecutor.

NodeExecutor Interface
NodeExecutor
- execute(input, config) → output


Implementations:

HttpNodeExecutor

PythonNodeExecutor

ConditionNodeExecutor

DelayNodeExecutor

WebhookNodeExecutor

Why this matters:

Open/Closed Principle

Easy to add new node types

Interviewers LOVE this

8️⃣ Failure Handling (This Separates Juniors from Seniors)
Failure Types

Transient (retryable)

Network timeout

Temporary external error

Permanent

Invalid config

Script error

Retry Policy (v0)
maxRetries = 3
retryDelay = exponential backoff


Retry flow:

FAILED → RETRYING → RUNNING


If retries exhausted:

FAILED → EXECUTION_FAILED

Partial Failures (Advanced but Valuable)

Later:

Allow workflows to continue on non-critical failures

Mark execution as PARTIAL_SUCCESS

Mentioning this shows design foresight.

9️⃣ Persistence Strategy (Critical for Resume)
Why Persist After Every Step?

Because:

Process crashes

Server restarts

Future scaling to multiple workers

What to persist:

Execution state

Node states

Outputs

On restart:

Reload execution

Resume from last successful node

This is exactly how Airflow, Temporal, etc. work internally.

🔟 Concurrency Model (v0 → v1)
v0: Thread Pool (Simple & Safe)

Fixed-size executor pool

One node execution = one task

Limits concurrency

Why interviewers accept this:

“Correctness first, then scalability”

v1 (Future):

Distributed workers

Queue-based execution (Redis / SQS)

You don’t need to build v1 — only design for it.

11️⃣ Idempotency (Huge Interview Topic)

Problem:

Node might execute twice due to retry or crash

Solution:

Each node execution has unique executionNodeId

Before executing:

Check if already SUCCESS → skip

You must be able to say:

“Our engine is idempotent at the node level.”

12️⃣ Observability (Non-Negotiable)

For every node execution:

Start log

End log

Error log

Duration

Metrics:

Execution duration

Failure rate

Retry count

This makes your system production-grade, not academic.

14️⃣ Why This Is 100% Implementable Solo

Single service

No distributed consensus

No expensive infra

No paid tools

No premature scaling

Yet:

Real orchestration logic

Real failure handling

Real system design

15️⃣ What Comes Next (Logical Order)

Next steps in correct engineering order:

Define Execution State Schema (DB tables)

Define NodeExecutor contracts

Implement basic engine loop

Support 2–3 node types first

Add retries + logs

Add scheduler triggers later