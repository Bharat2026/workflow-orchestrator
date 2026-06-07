# Database Guide: H2 Persistence & Schema

This document provides a comprehensive overview of the database integration, structure, and data flow within the Workflow Orchestrator (V1).

---

## **1. Connection Overview**

The application uses **H2 Database** in file-based mode for persistent state management.

### **Connection Parameters**
- **Type**: JDBC (Java Database Connectivity)
- **URL**: `jdbc:h2:./test_db` (Stored as `test_db.mv.db` in project root)
- **Driver**: `org.h2.Driver`
- **Username/Password**: Default (Empty)

### **Persistence Strategy**
The `JdbcExecutionRepository` implements a **Connection-per-Operation** pattern. 
- Every database interaction opens a fresh connection using `DriverManager`.
- Connections are automatically closed via Java's **try-with-resources** blocks.
- **Retries**: All operations are wrapped in a `runWithRetry` logic (3 attempts, 100ms delay) to handle transient `SQLExceptions`.

---

## **2. Database Schema**

The schema is automatically initialized on startup via `CREATE TABLE IF NOT EXISTS` statements in [JdbcExecutionRepository.java](file:///c:/Users/BHARA/Desktop/workflow-orchestrator/src/main/java/com/bharatkrishna/workfloworchestrator/infrastructure/persistence/JdbcExecutionRepository.java).

### **2.1 WORKFLOW_EXECUTIONS**
Tracks the high-level lifecycle of every workflow instance.

| Column | Data Type | Constraints | Purpose |
| :--- | :--- | :--- | :--- |
| `execution_id` | VARCHAR(255) | PRIMARY KEY | Unique UUID for this specific run. |
| `workflow_id` | VARCHAR(255) | NOT NULL | ID/Name of the workflow definition. |
| `status` | VARCHAR(50) | NOT NULL | `CREATED`, `RUNNING`, `COMPLETED`, `FAILED`. |
| `current_step_id` | VARCHAR(255) | | ID of the step currently being executed. |
| `started_at` | TIMESTAMP | NOT NULL | UTC start time. |
| `completed_at` | TIMESTAMP | | UTC completion time (Terminal states). |

### **2.2 STEP_EXECUTIONS**
Records detailed history and retry state for individual steps within a workflow.

| Column | Data Type | Constraints | Purpose |
| :--- | :--- | :--- | :--- |
| `step_id` | VARCHAR(255) | PK (Part 1) | Step ID from the workflow definition. |
| `execution_id` | VARCHAR(255) | PK (Part 2), FK | Link to parent `WORKFLOW_EXECUTIONS`. |
| `status` | VARCHAR(50) | NOT NULL | `PENDING`, `RUNNING`, `COMPLETED`, `FAILED`. |
| `attempt_count` | INT | DEFAULT 0 | Number of execution attempts (for retries). |
| `last_error` | TEXT | | Error message or stack trace from failure. |
| `retry_at` | TIMESTAMP | | Scheduled time for next retry attempt. |
| `started_at` | TIMESTAMP | NOT NULL | Start time of the current attempt. |
| `completed_at` | TIMESTAMP | | Completion time of the current attempt. |

---

## **3. Application Interaction Flow**

### **Key Patterns**
1. **Idempotent Upserts**: Uses H2's `MERGE INTO ... KEY(...)` syntax. This ensures that the engine can safely save state multiple times without duplication, which is essential for **crash recovery**.
2. **Crash Recovery (Resume)**: On engine restart, it queries `SELECT * FROM workflow_executions WHERE status = 'RUNNING'` to identify and resume interrupted workflows.
3. **Atomic State updates**: Every significant transition (e.g., Step Start, Step Success, Step Failure) triggers a database write before the next action is taken.

### **Data Flow Visualization**
1. **DurableWorkflowEngine** → Requests state change.
2. **JdbcExecutionRepository** → Executes SQL `MERGE` with automatic retry logic.
3. **H2 File System** → Flushes data to `test_db.mv.db`.
4. **Listeners** → Broadcasters only trigger *after* the database commit is confirmed.

---

## **4. Sample Operations**

### **Step Update Example**
```sql
MERGE INTO step_executions 
(step_id, execution_id, status, attempt_count, last_error, retry_at, started_at, completed_at) 
KEY (step_id, execution_id) 
VALUES (?, ?, ?, ?, ?, ?, ?, ?);
```

### **Workflow Recovery Example**
```sql
SELECT * FROM workflow_executions WHERE status = 'RUNNING';
```

---

## **5. Maintenance & Troubleshooting**

- **Database File**: The file `test_db.mv.db` in the project root contains all execution history.
- **Resetting State**: Deleting the `.mv.db` file will reset the engine to a clean state (all history lost).
- **Concurrency**: H2 in file mode handles basic concurrency, but high-load scenarios should eventually transition to PostgreSQL (as planned for V2).
