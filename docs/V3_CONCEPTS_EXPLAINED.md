# V3 Concepts Explained - Complete Guide

**For**: Understanding V3.1-V3.3 (what we just built) and V3.4 (what's next)

This document explains the concepts, architecture, and decisions behind V3 features.

---

## Part 1: Core Concepts

### Concept 1: DAG (Directed Acyclic Graph) - V3.1

**What It Is**:
A mathematical structure representing a workflow where:
- **Directed**: Nodes have a direction (Step A → Step B)
- **Acyclic**: No cycles (no infinite loops)
- **Graph**: Collection of nodes (steps) and edges (dependencies)

**Real-World Example**:
```
Pizza Delivery Workflow:
           ┌──────────────┐
           │ ReceiveOrder │
           └──────┬───────┘
                  │
          ┌───────┴────────┐
          │                │
    ┌─────▼────┐    ┌─────▼─────┐
    │ CheckPay │    │ MakePizza  │
    └─────┬────┘    └─────┬─────┘
          │                │
          └───────┬────────┘
                  │
          ┌───────▼────────┐
          │   DeliverPizza  │
          └────────────────┘
```

**Key Properties**:

1. **Dependencies**: A step can wait for multiple upstream steps
   ```
   DeliverPizza depends on: [CheckPay, MakePizza]
   → Must wait for BOTH to complete before running
   ```

2. **Parallelism**: Independent steps run simultaneously
   ```
   CheckPay and MakePizza have NO dependency on each other
   → Can run at the SAME TIME on different threads
   ```

3. **Cycle Detection**: System prevents infinite loops
   ```
   Bad: A → B → C → A (circular!)
   System rejects this at registration time
   ```

**Why It Matters**:
- Represents real business processes (payment + preparation parallel)
- Enables resource efficiency (parallel work happens naturally)
- Prevents accidental infinite loops

---

### Concept 2: Parallel Execution - V3.2

**What It Is**:
Multiple workflow steps running simultaneously on different CPU threads.

**Without Parallelism** (V1-V2):
```
Timeline:
0s    --> Step A runs (2s)        --> done at 2s
2s    --> Step B runs (1s)        --> done at 3s
3s    --> Step C runs (1s)        --> done at 4s
Total Time: 4 seconds
CPU Usage: 25% (only 1 thread busy at a time)
```

**With Parallelism** (V3.2):
```
Timeline:
0s    --> Step A runs (2s) ║ Step B runs (1s) ║ Step C runs (1s)
         (on Thread 1)    ║ (on Thread 2)   ║ (on Thread 3)
         
1s    --> All 3 still running...
         
2s    --> Step A done, Step B done, Step C done
Total Time: 2 seconds
CPU Usage: 300% (3 cores working)
```

**Time Saved: 50%!**

**How It Works**:

1. **Thread Pool**: Maintains 5 worker threads by default
2. **Work Queue**: Holds submitted steps waiting to run
3. **Worker Threads**: Pick work from queue and execute
4. **Context Switching**: OS schedules threads fairly

**In Code**:
```java
ExecutorService executor = Executors.newFixedThreadPool(5);

// Submit Step A
executor.submit(() -> executeStep("A"));

// Submit Step B (doesn't wait for A!)
executor.submit(() -> executeStep("B"));

// Submit Step C (doesn't wait for A or B!)
executor.submit(() -> executeStep("C"));

// All three run simultaneously!
```

**Critical For Production**:
- **Resource Efficiency**: Better CPU utilization
- **Throughput**: Workflows complete faster
- **Cost Savings**: Need fewer servers for same workload

---

### Concept 3: Conditional Branching & Expressions - V3.3

**What It Is**:
Workflows that make intelligent decisions at runtime based on data.

**Without Conditional Logic** (V1-V2):
```
Order Processing
  → Step 1: Validate Order
  → Step 2: Process Payment (ALWAYS)
  → Step 3: Send Confirmation (ALWAYS)
  
Problem: ALL orders go through payment!
No ability to route based on order properties
```

**With Conditional Logic** (V3.3):
```
Order Processing
  → Step 1: Validate Order
     ├─ if (amount > $5000) → Requires Manager Approval
     ├─ if (customer is VIP) → Fast Track
     └─ else → Standard Processing
  → Step 2: Appropriate next step (depends on decision)
  → Step 3: Process Payment
  → Step 4: Send Confirmation
```

**How Expressions Work**:

**1. Lexical Analysis (Tokenization)**:
Input: `"amount > 5000 && status == 'APPROVED'"`
Output: `[ID(amount), GT, NUM(5000), AND, ID(status), EQ, STR(APPROVED)]`

```
This breaks the string into recognizable pieces:
- Variables: amount, status
- Operators: >, &&, ==
- Literals: 5000, 'APPROVED'
```

**2. Parsing (Building AST)**:
Tokens => Abstract Syntax Tree

```
                    AND
                   /   \
                  /     \
               GT        EQ
              / \        / \
           amount 5000  status "APPROVED"
```

This tree respects operator precedence (e.g., `*` before `+`)

**3. Evaluation (Walking the Tree)**:
```
Evaluate GT: amount=6000 > 5000 ?  → true
Evaluate EQ: status="APPROVED" == "APPROVED" ?  → true
Evaluate AND: true && true ?  → true
Result: TRUE → Take this branch!
```

**Why Custom Expression Engine**:
- **No External Dependencies**: Pure Java, no eval() security issues
- **Type Safe**: Proper type coercion
- **Efficient**: Parsed once, evaluated many times (caching possible)
- **Auditable**: Can trace what expressions are used

**Real Example**:
```
Condition: "riskScore > 80 && amount > 10000"

Step evaluation:
1. Get riskScore from context: 85
2. Get amount from context: 15000
3. Evaluate: 85 > 80 → true
4. Evaluate: 15000 > 10000 → true
5. AND both: true && true → true
6. RESULT: Route to ManualReview branch

vs

Condition: "riskScore > 80 && amount > 10000"
If evaluated on: riskScore=45, amount=15000
1. Evaluate: 45 > 80 → false
2. Don't even evaluate second part (short-circuit!)
3. RESULT: false, take default branch
```

---

## Part 2: Data Flow Architecture

### How Data Flows Through Workflow (V3.1-V3.3)

**Current State** (Before V3.4):
```
┌─────────────────┐
│   Begin Workflow │
└────────┬────────┘
         │
         ▼
┌─────────────────────┐
│ Step A: Validate   │
│ Output: {
│   valid: true,
│   errors: []
│ }
└────────┬────────────┘
         │
         ├──────────────────┐
         │                  │
         ▼                  ▼
    ┌────────┐    ┌───────────────┐
    │ Step B │    │ Step C Check  │ (depends on A + riskScore)
    │Prepare │    │ ??? How does  │ 
    │        │    │ it know?      │
    └────┬───┘    └───────┬───────┘
         │                │
         └────────┬───────┘
                  ▼
         ┌─────────────────┐
         │ Step D: Process │
         └─────────────────┘
```

**Problem**: Step outputs exist but there's **NO centralized way** for steps to access each other's outputs

**After V3.4** (What We're Building):
```
┌──────────────────────────────────────────────────────────┐
│              WorkflowContext (Shared State)              │
│                                                          │
│  {                                                       │
│    "user": {...},                                        │
│    "order": {...},                                       │
│    "validation": {...},                                  │
│    "riskScore": 45,                                      │
│    "isApproved": false                                   │
│  }                                                       │
├──────────────────────────────────────────────────────────┤
│                                                          │
│  Step A                 Step B              Step C       │
│  Writes:               Writes:             Writes:      │
│  context["user"]       context["order"]    context       │
│                                           ["riskScore"]  │
│                                                          │
│  ┌──────────┐        ┌──────────┐       ┌──────────┐    │
│  │ Reads: - │        │ Reads:   │       │ Reads:   │    │
│  │ Writes:  │        │ context  │       │ context[ │    │
│  │ context  │        │["user"]  │       │"riskScore│    │
│  │["user"]  │        │          │       │"]        │    │
│  └────┬─────┘        └────┬─────┘       └────┬─────┘    │
│       │                   │                   │          │
│       └───────────────────┴───────────────────┘          │
│                                                          │
└──────────────────────────────────────────────────────────┘

All steps can READ from context (except their own writes)
All steps can WRITE to context
Context is TRANSACTIONAL (saved after each step)
```

---

## Part 3: V3.4 - Execution Context (Next Priority)

### What Problem Does V3.4 Solve?

**Current Problem**:
```
Step outputs are captured in StepExecution.output
But:
1. No way for NEXT step to easily access previous outputs
2. No shared state across workflow
3. Conditions can't evaluate complex data
4. Event payloads have nowhere to live
```

**V3.4 Solution**:
```
Introduce WorkflowContext:
- Single "state bag" for the entire workflow
- Every step reads from it, writes to it
- Persisted to database after each step
- Versioned to prevent concurrent conflicts
```

### Architecture: WorkflowContext

**Data Model**:
```java
class WorkflowContext {
    // Shared mutable state written by steps
    Map<String, Object> state;
    
    // Immutable view of step outputs (read-only after step completes)
    Map<String, Object> stepResults;
    
    // Metadata: when each step completed (for audit trail)
    Map<String, Instant> timestamps;
    
    // Version for optimistic concurrency control
    long version;
}
```

**Example Content**:
```json
{
  "state": {
    "user": {"id": 123, "name": "John", "email": "john@example.com"},
    "order": {"id": 999, "amount": 5000, "items": [...]},
    "isApproved": true,
    "approver": "manager@company.com"
  },
  "stepResults": {
    "ValidateUser": {"valid": true, "score": 95},
    "CheckFraud": {"riskScore": 15, "status": "LOW_RISK"},
    "ApproveOrder": {"approved": true, "timestamp": "2026-03-22T10:15:30Z"}
  },
  "timestamps": {
    "ValidateUser": "2026-03-22T10:15:00Z",
    "CheckFraud": "2026-03-22T10:15:05Z",
    "ApproveOrder": "2026-03-22T10:15:30Z"
  },
  "version": 3
}
```

### Lifecycle: How It Works in Engine

**Step-by-Step Flow**:

```
Workflow Execution
│
├─ Loop iteration 1:
│  ├─ Find executable steps: [StepA]
│  ├─ LOAD context from database for execution
│  ├─ Execute Step A
│  │  ├─ Step A reads from context["user"]
│  │  ├─ Step A computes result
│  │  └─ Step A writes to context["order"] = {...}
│  ├─ SAVE context back to database (version becomes 2)
│  └─ Repeat loop
│
├─ Loop iteration 2:
│  ├─ Find executable steps: [StepB, StepC]
│  ├─ LOAD context from database for execution
│  ├─ Execute StepB (parallel)
│  │  └─ Reads context["order"]
│  ├─ Execute StepC (parallel)
│  │  └─ Reads context["user"]
│  ├─ SAVE context back to database (version becomes 3)
│  └─ Repeat loop
│
└─ Workflow completes
```

**Versioning** (Prevent Lost Updates):
```
Initial: version = 0

Thread 1 reads: version = 0        Thread 2 reads: version = 0
Thread 1 modifies context          Thread 2 modifies context
Thread 1 writes: version = 1       Thread 2 tries to write: version = 1
                                   DATABASE REJECTS! (version conflict)
                                   Thread 2 retries: reads version 1, updates to 2
```

### How Conditional Expressions Use Context

**Before V3.4**:
```
Condition: "amount > 5000"
Engine: "Where do I get 'amount'?" 
❌ No centralized place to look
```

**After V3.4**:
```
Condition: "context['order'].amount > 5000"
Engine:
1. Load context: {order: {amount: 6500}}
2. Evaluate: 6500 > 5000
3. Result: TRUE → Take this branch
✅ Clear, consistent data source
```

### How Event-Driven Workflows Use Context

**After V3.4** (Event Example):
```
External Event: PaymentConfirmed
  Payload: {transactionId: "TXN-123", status: "SUCCESS"}

Engine:
1. Load context
2. Update context with event payload
3. Wake up WaitForPayment step
4. Next iteration finds it ready
5. Step executes with access to context["transactionId"]
✅ Event data available workflow-wide
```

---

## Part 4: Why This Ordering Matters

### Dependency Chain Explained

```
┌─────────────────────────────────────────────────────┐
│ V3.1: DAG + V3.2: Parallel                          │
│ (How to structure + execute workflows)              │
└──────────────────┬──────────────────────────────────┘
                   │
                   ├─ V3.3: Conditional Branching
                   │ (Needs to route based on data)
                   │
                   └─ Reads from: Step outputs (embedded)
                   
                   
                        ↓ PROBLEM ↓
                   
                   V3.3 doesn't have a clean way to
                   access context for conditions
                   
                   → Conditional Resolver uses
                     RuntimeContextAdapter hack
                     (temporary workaround)
                   
                   
                        ↓ SOLUTION ↓
                   
┌────────────────────────────────────────────────────────┐
│ V3.4: Execution Context                               │
│ (Centralized state management)                         │
└──────────────────┬──────────────────────────────────────┘
                   │
                   └─ NOW ALL OF THESE UNLOCK:
                   
                      ├─ V3.5: Event-Driven
                      │ (External events update context)
                      │
                      ├─ V3.6: Cron/Timers
                      │ (Scheduled tasks read context)
                      │
                      ├─ V3.10: Plugins
                      │ (HTTP/DB steps use shared context)
                      │
                      └─ Better V3.3 Implementation
                         (Clean context access for conditions)
```

---

## Part 5: Production Concerns

### Thread Safety (V3.2-V3.4 Combined)

**Challenge**: 
- Multiple threads modifying context simultaneously
- Must not lose updates
- Must not corrupt state

**Solution: Optimistic Locking**
```
Thread 1: Read context (version=5)
Thread 2: Read context (version=5)

Thread 1 makes changes → Write (expects version=5)
         → SUCCESS: writes with version=6

Thread 2 makes changes → Write (expects version=5)
         → FAILURE: version is now 6!
         → Retry: read again (version=6), merge changes, write (version=7)
```

**In Code**:
```java
// Within transaction:
// 1. Read current version
WorkflowContext current = repo.get(executionId);

// 2. Modify
current.setState("approved", true);

// 3. Write back - ATOMIC CHECK
repo.save(executionId, current);  
// Under the hood:
// UPDATE workflow_context 
// SET context_json = ?, context_version = ? + 1
// WHERE execution_id = ? AND context_version = ?
// If WHERE clause matches: SUCCESS
// If WHERE clause doesn't match: OPTIMISTIC LOCK EXCEPTION
```

### Size Management

**Problem**: Workflow runs for 1 year, accumulates gigabytes
```
Each step writes to context:
Day 1: 1KB
Day 2: 1KB (total: 2KB)
Day 3: 1KB (total: 3KB)
...
Year 1: 365MB total (reasonable)

But in pathological case:
Step writes 100MB to context per execution
1000 executions per day
→ 100GB storage after 3 days ❌ Not sustainable
```

**V3.4 Solution**: Size limits
```
WorkflowContext:
  maxSize = 10MB per workflow execution
  
If context grows beyond:
  → Reject writes with error
  → Force application to clean up old data
  → Or split into multiple workflows
  
This is a HARD BOUNDARY
```

### Crash Recovery

**Scenario**: Engine crashes AFTER step completes but BEFORE context saved

```
timeline:
┌────────────────────────────┐
│ Step A Executes            │ COMPLETE
├────────────────────────────┤
│ Modifies Context           │ IN MEMORY
├────────────────────────────┤
│ CRASH! (power failure)     │ ← NO SAVE!
├────────────────────────────┤
│ Restart                    │
├────────────────────────────┤
│ Step A was in RUNNING      │
│ But context not saved      │
│ → Rerun Step A again?      │ IDEMPOTENCY CHECK
```

**V3.4 Solution**: Each step is transactional
```
BEFORE Step A:
  Save context to database START OF STEP (backup point)

AFTER Step A:
  Save new context (rollforward point)
  
On restart:
  Check if Step A is RUNNING (yes, crashed)
  Check if Step A is IDEMPOTENT (yes)
  Restart Step A (will re-write same context)
  Continue workflow
```

---

## Part 6: Building V3.4 (Your Checklist)

### Phase 1: Domain Model (Day 1)

```java
// 1. Create WorkflowContext.java
class WorkflowContext {
    String executionId;
    Map<String, Object> state;
    Map<String, Object> stepResults;
    Map<String, Instant> timestamps;
    long version;
    
    // Validation
    public void validateSize() throws ContextSizeExceededException;
    public void setContextValue(String key, Object value);
    public Object getContextValue(String key);
    public void setStepOutput(String stepId, Object output);
}

// 2. Create ExecutionContextRepository.java (interface)
interface ExecutionContextRepository {
    WorkflowContext getContext(String executionId) throws NotFoundException;
    void saveContext(WorkflowContext context) throws OptimisticLockException;
    void deleteContext(String executionId);
}

// 3. Write tests for both
Tests: Serialization, size validation, versioning
```

### Phase 2: Persistence (Day 2-3)

```
// 1. Database schema
CREATE TABLE workflow_context (...)

// 2. Implement JdbcExecutionContextRepository
class JdbcExecutionContextRepository implements ExecutionContextRepository {
    // Map to/from JSON
    // Handle optimistic locking
    // Support H2 and MySQL
}

// 3. Tests: CRUD operations, optimistic locking scenario
```

### Phase 3: Engine Integration (Day 3-4)

```
// 1. Modify DurableWorkflowEngine
Before executeStep:
  - Load context
  - Pass to step executor
  
After executeStep:
  - Save context
  - Increment version

// 2. Update StepExecutor interface
interface StepExecutor {
    StepResult execute(StepContext context, WorkflowContext workflow);
    // ↑ Note: workflowContext is NEW parameter
}

// 3. Tests: End-to-end with parallel steps
```

### Phase 4: Integration & Hardening (Day 4-5)

```
// 1. Verify concurrent write scenarios
// 2. Verify crash recovery
// 3. Verify context is properly isolated per workflow execution
// 4. Performance test: How fast can we R/W context?
// 5. Run full test suite: Ensure no regressions
```

---

## Summary

**V3.1-V3.3 Completed**:
- DAG gives structure to workflows
- Parallel execution gives speed  
- Conditional logic gives intelligence

**V3.4 Enables Everything Else**:
- Execution Context provides the "memory" workflows need
- Blocks V3.5, V3.6, V3.10 until done
- 4-5 days of focused development

**After V3.4**:
- Event-driven workflows (V3.5) ✅ Unblocked
- Scheduled workflows (V3.6) ✅ Unblocked
- Plugin system (V3.10) ✅ Unblocked
- Multi-tenancy (V3.9) ✅ Possible

**Production Readiness**:
- Optimistic versioning prevents conflicts
- Size limits prevent resource exhaustion
- Transaction boundaries ensure crash recovery
- Fully audit trail (timestamps tracked)

