Workflow Orchestration Platform
Data Model Design (V0)
1. Purpose of This Document

This document defines the core data model for the V0 implementation of the Workflow Orchestration Platform.

The data model focuses on:

Explicit state representation

Strong consistency

Clear relationships

Ease of reasoning and debugging

The goal is to support correct workflow execution rather than high-scale optimization.

2. Data Store Selection (V0)
Chosen Approach

Relational Database

Rationale

Strong consistency guarantees

Clear schema and relationships

Explicit state transitions

Easier debugging and observability

Interview-friendly and widely understood

📌 Examples (not locked):

PostgreSQL

MySQL

H2 (local development)

3. Core Entities Overview

The system is centered around four core entities:

WorkflowDefinition

WorkflowTaskDefinition

WorkflowExecution

TaskExecution

These entities separate definition-time data from runtime execution data.

This separation is critical for correctness and future scalability.

4. Entity Definitions
4.1 WorkflowDefinition

Represents a versioned definition of a workflow.

Fields:

id (UUID / Long) — primary key

name — human-readable name

version — workflow version

description — optional

created_at

updated_at

Notes:

Workflow definitions are immutable once used for execution

New changes create a new version

4.2 WorkflowTaskDefinition

Represents a task within a workflow definition.

Fields:

id

workflow_definition_id — foreign key

task_name

task_type

task_order — execution order (integer)

task_config — JSON / text

created_at

Notes:

Tasks are strictly ordered in V0

DAG support is explicitly deferred

4.3 WorkflowExecution

Represents a single execution instance of a workflow.

Fields:

id

workflow_definition_id

status

CREATED

RUNNING

COMPLETED

FAILED

started_at

completed_at

failure_reason — nullable

Notes:

Execution status is the source of truth

Each execution is independent and immutable after completion

4.4 TaskExecution

Represents the execution of a single task within a workflow execution.

Fields:

id

workflow_execution_id

task_definition_id

status

PENDING

RUNNING

SUCCEEDED

FAILED

started_at

completed_at

error_message — nullable

logs — text / reference

Notes:

One TaskExecution per task per workflow execution

Explicit state transitions are required

5. Relationships

WorkflowDefinition
   |
   | 1-to-many
   v
WorkflowTaskDefinition

WorkflowDefinition
   |
   | 1-to-many
   v
WorkflowExecution
   |
   | 1-to-many
   v
TaskExecution

This hierarchy ensures:

Clear lineage

Easy debugging

Deterministic execution behavior

6. State Transition Model
WorkflowExecution State Machine

CREATED → RUNNING → COMPLETED
                ↘
                 FAILED

TaskExecution State Machine

PENDING → RUNNING → SUCCEEDED
                   ↘
                    FAILED

                    📌 All transitions must be:

Explicit

Persisted

Validated in code

7. Consistency & Transaction Boundaries (V0)

Task execution state updates occur within database transactions

Only one task per workflow execution may be RUNNING at a time

State is always read from the database before execution decisions

This ensures correctness over performance.

8. Indexing (Basic)

Suggested indexes:

workflow_execution.status

task_execution.workflow_execution_id

task_execution.status

No premature optimization.

9. Design Trade-Offs
Decision	Reason
Relational DB	Clarity & consistency
Explicit states	Debuggability
Ordered tasks	Simpler execution
JSON task config	Flexibility without schema explosion

10. Future Evolution (Non-Implemented)

Planned evolutions include:

DAG-based task graphs

Retry metadata

Idempotency keys

Task execution attempts table

Partitioning for scale

These are intentionally deferred.

11. Document Evolution

This data model reflects the current V0 architecture and will evolve with system requirements.

Major changes will be recorded in the decision log.

End of Document
