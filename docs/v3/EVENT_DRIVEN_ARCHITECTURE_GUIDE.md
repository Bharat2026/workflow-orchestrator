# Event-Driven Workflow Architecture - Complete Guide
## Crystal Clear Concepts, Why, How, and Implementation

---

## 1. PROBLEM STATEMENT: Why Event-Driven?

### Traditional Synchronous Workflows (What We Had Before)
```
START → Step A → Step B → Step C → End
```
- **Problem**: Steps execute in sequence. If Step B needs external data (payment confirmation, email sent, approval granted), the workflow must PAUSE and WAIT.
- **Bad Outcome**: Workflows block indefinitely consuming resources (thread, memory, database connection).

### Event-Driven Workflows (What We're Building)
```
START → Step A → [WAIT_FOR_EVENT: "PaymentReceived"] → Step B → End

External System (Payment Gateway):
  Payment processed → Sends "PaymentReceived" event → Workflow wakes up immediately
```
- **Benefit**: Workflow pauses without consuming resources. When event arrives, workflow resumes automatically.
- **Scalability**: 10,000 workflows can wait in database for only 100 bytes each, vs. 10,000 threads consuming 1MB each.

---

## 2. CORE CONCEPTS

### 2.1 What is an Event?
An **event** is a notification that something happened in an external system.

**Real-world examples:**
- Order placed (e-commerce) → Start order-processing workflow
- Payment received (payment gateway) → Resume payment-waiting step
- File uploaded (cloud storage) → Start file-processing workflow
- User approved (ticket system) → Resume approval-waiting step

**Event Structure:**
```java
Event {
  id: "evt_12345",                    // Unique identifier
  type: "PaymentReceived",            // What happened
  payload: {                          // What data came with it
    orderId: "order_789",
    amount: 99.99,
    currency: "USD"
  },
  correlationId: "order_789",         // Link event to workflow
  executionId: "exec_456",            // Which workflow to resume
  timestamp: 2026-04-19 10:30:00,    // When it happened
  status: PENDING/PROCESSED/TIMEOUT,  // Current state
  source: "payment-gateway"           // Where it came from
}
```

### 2.2 What is a Waiting Step?
A **waiting step** is a workflow step that pauses and waits for an external event.

**Declaration in Workflow:**
```json
{
  "stepId": "pay-wait",
  "name": "Wait for Payment",
  "type": "WAIT_FOR_EVENT",
  "config": {
    "eventType": "PaymentReceived",
    "timeoutSeconds": 3600  // Wait max 1 hour
  }
}
```

**What Happens:**
1. Workflow reaches this step
2. WaitForEventStepHandler creates a WaitingStep record in DB
3. Workflow PAUSES (doesn't execute next step)
4. External system sends PaymentReceived event
5. EventHandler detects the event
6. EventHandler finds matching WaitingStep
7. Workflow resumes from paused state
8. Next step executes with event data available

### 2.3 Event Lifecycle
```
External System    Workflow Database                    Workflow Engine
     |                    |                                    |
     | 1. Event occurs    |                                    |
     |----------> SAVE EVENT (PENDING) -------->           
     |           With executionId, eventType
     |
     |          2. Poll for event
     |                    | <-------- CHECK WAITING_STEPS ------|
     |                                                          |
     |          3. Event matches waiting step
     |                    | <-------- FIND MATCHING STEP -------|
     |
     |          4. Mark event PROCESSED
     |                    | UPDATE event status
     |                    | MARK WaitingStep as resumed
     |
     |                    |---------> TRIGGER WORKFLOW RESUME ---> Continue from next step
```

---

## 3. ARCHITECTURE: Key Components

### 3.1 Event Domain Models

#### Event.java
```java
public class Event {
  private String id;                  // UUID: "evt_abc123"
  private String type;                // "PaymentReceived"
  private Object payload;             // {orderId, amount, ...}
  private String correlationId;       // "order_123" (for linking)
  private String executionId;         // "exec_456" (which workflow)
  private EventStatus status;         // PENDING → PROCESSED → TIMEOUT
  private Instant timestamp;          // When event occurred (immutable)
  private Instant processedAt;        // When workflow processed it
  private String source;              // "payment-gateway"
  private String errorMessage;        // If status = FAILED
}
```

**Purpose**: Immutable audit trail of ALL external events. Even if workflow fails, we have the event data for retry/replay.

#### EventStatus.java
```java
PENDING    → Event received, waiting for workflow to process
PROCESSED  → Workflow successfully processed the event
TIMEOUT    → The waiting step expired without event arriving
FAILED     → Error during processing
```

#### WaitingStep.java
```java
public class WaitingStep {
  private Long id;              // Database ID
  private Long executionId;     // "Which workflow?"
  private String stepId;        // "pay-wait" (which step sleeping)
  private String eventType;     // "PaymentReceived" (what to look for)
  private Instant timeoutAt;    // When to give up waiting
  private Instant createdAt;    // When step started waiting
}
```

**Purpose**: Tracks which workflows are currently paused waiting for which events. Acts as an index to find workflows quickly when event arrives.

#### EventTrigger.java
```java
public class EventTrigger {
  private String eventType;                    // "PaymentReceived"
  private String workflowDefinitionId;         // "order-processing"
  private Map<String, Object> filters;         // {region: "US", amount: ">100"}
  private boolean active;                      // Can be disabled
}
```

**Purpose**: Routes events to workflows. "When PaymentReceived arrives, start order-processing workflow (if filters match)."

---

### 3.2 Core Handlers & Services

#### WaitForEventStepHandler (The "Pause" Handler)
```
Workflow reaches "Wait for Payment" step
         |
         v
WaitForEventStepHandler.execute(step, context, executionContext)
         |
         +---> Extract config: eventType="PaymentReceived", timeout=3600s
         |
         +---> Extract executionId from ExecutionContext
         |
         +---> Create WaitingStep record in database:
         |     - executionId: "exec_456"
         |     - stepId: "pay-wait"
         |     - eventType: "PaymentReceived"
         |     - timeoutAt: NOW + 3600 seconds
         |
         +---> Save to database
         |
         +---> Return StepResult.SUCCESS
         |     (Step itself completes; workflow pauses at next step)
         v
Workflow does NOT execute next step (because we return no transition)
```

**Key Insight**: The step SUCCEEDS immediately. We're not waiting for the event synchronously. The workflow just registers "I'm waiting for this event" and pauses.

#### EventTimeoutPoller (The "Timeout Cleanup" Service)
```
Every 10 seconds (configurable):
         |
         v
EventTimeoutPoller.pollExpiredWaitingSteps()
         |
         +---> Query database: "SELECT * FROM waiting_steps WHERE timeout_at <= NOW()"
         |
         +---> For each expired waiting step:
         |     - Mark associated event as TIMEOUT
         |     - Delete the WaitingStep record
         |     - Log the timeout
         |
         v
Keeps database clean; prevents stale records
```

**Why?** Without this, if event never arrives, workflow waits forever. Timeout poller ensures we eventually give up and fail gracefully.

---

### 3.3 Data Persistence Layer

#### EventRepository (Interface)
```java
// Event Storage
Event saveEvent(Event event);
Event getEventById(String eventId);
List<Event> getEventsByType(String eventType, int limit);
List<Event> getEventsByExecutionId(String executionId);
List<Event> getEventsByCorrelationId(String correlationId);

// Event Triggers (Routing)
EventTrigger createEventTrigger(EventTrigger trigger);
EventTrigger getEventTriggerByType(String eventType);
String getWorkflowIdForEvent(String eventType, Map<String, Object> payload);

// Waiting Steps (Pause Tracking)
void saveWaitingStep(Long executionId, String stepId, String eventType, long timeoutMs);
void removeWaitingStep(Long executionId, String stepId);
List<WaitingStep> getWaitingStepsForEvent(String eventType);
List<WaitingStep> getExpiredWaitingSteps();

// Status Updates
void updateEventStatus(String eventId, EventStatus status);
void markEventProcessed(String eventId, String executionId);
```

#### JdbcEventRepository (JDBC Implementation)
- Implements all EventRepository methods
- Stores events in `event_history` table (audit trail)
- Stores waiting steps in `waiting_steps` table (pause index)
- Stores event triggers in `event_triggers` table (routing rules)

---

## 4. EXECUTION FLOW: End-to-End Scenario

### Scenario: Order Processing Workflow
```
Workflow Definition:
  START → Validate Order → WAIT_FOR_EVENT(PaymentReceived,timeout=1hr) → Send Confirmation → END

External System Timeline:
  10:00 - Order created, workflow starts
  10:05 - Workflow paused at PaymentReceived wait step
  10:35 - Payment gateway processes payment, sends event
  10:35 - Workflow resumes automatically from wait step
  10:36 - Confirmation email sent
  10:36 - Workflow completes
```

### STEP-BY-STEP EXECUTION

**At 10:00 - Workflow Starts**
```
1. API: POST /workflows/order-processing
2. DurableWorkflowEngine.start(definition)
3. Create ExecutionContext (stores execution state)
4. Execute "Validate Order" step → SUCCESS
5. Move to next step: "WAIT_FOR_EVENT(PaymentReceived)"
```

**At 10:05 - Wait Step Reached**
```
1. Engine calls WaitForEventStepHandler for WAIT_FOR_EVENT step
2. Handler extracts: eventType="PaymentReceived", timeout=3600s
3. Handler extracts: executionId="exec_123" from ExecutionContext
4. Handler calls eventRepository.saveWaitingStep(
     executionId=123,
     stepId="pay-wait",
     eventType="PaymentReceived",
     timeoutMs=3600000
   )
5. Database:
   INSERT INTO waiting_steps VALUES (
     id=1,
     execution_id=123,
     step_id='pay-wait',
     event_type='PaymentReceived',
     timeout_at='2026-04-19 11:05:00',
     created_at='2026-04-19 10:05:00'
   )
6. Handler returns StepResult.SUCCESS
7. Engine pauses workflow (doesn't execute next step)
8. Workflow execution record shows: status=PAUSED, current_step=pay-wait
9. No threads/memory consumed; just DB record ✅
```

**At 10:30 - Timeout Poller Runs (every 10 seconds)**
```
Query: SELECT * FROM waiting_steps WHERE timeout_at <= NOW()
Result: No expired steps yet (timeout is 11:05)
Action: Nothing
```

**At 10:35 - External System Sends Event**
```
External System (Payment Gateway):
POST /webhook/events
Body: {
  "type": "PaymentReceived",
  "payload": {
    "orderId": "order_123",
    "amount": 99.99,
    "transactionId": "txn_xyz"
  }
}

Application:
1. EventController receives webhook
2. Creates Event object with:
   type="PaymentReceived"
   payload={orderId, amount, ...}
   correlationId="order_123"
   status=PENDING
3. eventRepository.saveEvent(event)
4. Database:
   INSERT INTO event_history VALUES (
     event_id='evt_123',
     event_type='PaymentReceived',
     payload='{...json...}',
     correlation_id='order_123',
     status='PENDING',
     timestamp='2026-04-19 10:35:00'
   )
5. EventHandler looks up: "Which workflow triggered by PaymentReceived?"
6. Query event_triggers: getEventTriggerByType("PaymentReceived")
7. Result: workflowDefinitionId="order-processing"
8. BUT ALSO: Check if any workflow is WAITING for PaymentReceived:
   Query waiting_steps: SELECT * FROM waiting_steps WHERE event_type='PaymentReceived'
   Result: execution_id=123, stepId='pay-wait'
9. EventHandler calls:
   continueWorkflowExecution(executionId=123)
10. Engine resumes workflow from paused state
11. Stores event payload in ExecutionContext so next step can access it
12. Updates event status to PROCESSED
```

**At 10:36 - Workflow Resumes + Completes**
```
1. Engine loads ExecutionContext for execution_id=123
2. ExecutionContext contains: event_PaymentReceived_payload = {...}
3. Engine moves to next step: "Send Confirmation"
4. Step handler can access event data:
   adapter.getValue("event_PaymentReceived_payload")
   → {orderId: "order_123", amount: 99.99, ...}
5. Send confirmation email with order details
6. Return SUCCESS
7. No more steps → Workflow COMPLETED
8. Database cleanup:
   - Remove WaitingStep record
   - Mark Workflow execution COMPLETED
   - Update Event status PROCESSED
```

**At 11:05 - Timeout Would Fire (If Event Hadn't Arrived)**
```
EventTimeoutPoller runs every 10s
Query: SELECT * FROM waiting_steps WHERE timeout_at <= NOW()
Result: execution_id=123, step_id='pay-wait' (if event hadn't arrived)
Action:
1. Mark event as TIMEOUT (if one was started)
2. Delete WaitingStep record
3. Strategy for workflow:
   - Mark workflow as TIMEOUT
   - Log the failure
   - Optionally retry workflow
   - Send alert to operations
```

---

## 5. DATABASE SCHEMA

### event_history Table
```sql
CREATE TABLE event_history (
  event_id VARCHAR(50) PRIMARY KEY,
  event_type VARCHAR(100),                   -- "PaymentReceived"
  payload TEXT,                              -- JSON: {orderId, amount, ...}
  correlation_id VARCHAR(100),               -- "order_123" (tenant/resource ID)
  execution_id VARCHAR(50),                  -- "exec_123" (which workflow)
  status VARCHAR(20),                        -- PENDING, PROCESSED, TIMEOUT, FAILED
  source VARCHAR(100),                       -- "payment-gateway"
  timestamp TIMESTAMP,                       -- When event occurred
  processed_at TIMESTAMP,                    -- When workflow processed it
  error_message TEXT,                        -- If status=FAILED
  created_at TIMESTAMP DEFAULT NOW()
);

INDEXES:
  - PRIMARY KEY (event_id)               -- Find event by ID
  - INDEX (event_type, timestamp)        -- Find events by type
  - INDEX (correlation_id)               -- Find events by resource
  - INDEX (execution_id)                 -- Find events for workflow
  - INDEX (status, timestamp)            -- Find pending/timeout events
```

### waiting_steps Table
```sql
CREATE TABLE waiting_steps (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  execution_id BIGINT,                       -- "Which workflow?"
  step_id VARCHAR(100),                      -- "pay-wait"
  event_type VARCHAR(100),                   -- "PaymentReceived"
  timeout_at TIMESTAMP,                      -- When to give up
  created_at TIMESTAMP DEFAULT NOW()
);

INDEXES:
  - PRIMARY KEY (id)
  - INDEX (execution_id, step_id)        -- Find specific waiting step
  - INDEX (event_type)                   -- Find all waiting for event type
  - INDEX (timeout_at)                   -- Find expired steps (for timeout poller)
```

### event_triggers Table
```sql
CREATE TABLE event_triggers (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  event_type VARCHAR(100),                   -- "PaymentReceived"
  workflow_definition_id VARCHAR(100),       -- "order-processing"
  filters TEXT,                              -- JSON filters: {region: "US"}
  is_active BOOLEAN,                         -- True/False
  created_by VARCHAR(100),
  created_at TIMESTAMP DEFAULT NOW()
);

INDEXES:
  - PRIMARY KEY (id)
  - UNIQUE INDEX (event_type, is_active) -- Find trigger by type
```

---

## 6. KEY DESIGN DECISIONS & WHY

### Decision 1: Pause Without Consuming Resources
**Why?** 
- If we spawn a thread for each waiting step, 10,000 workflows = 10,000 threads = massive memory overhead
- Database can store 10,000 rows (each 100 bytes) in < 1MB

**How?**
- Store WaitingStep in database
- Workflow pauses (thread returns to pool)
- When event arrives, query database to find waiting workflows
- Resume only the matching workflows

### Decision 2: Immutable Event Audit Trail
**Why?**
- Compliance: Prove what events arrived and when
- Debugging: Trace workflow problems back to event data
- Replay: If workflow fails, replay with same event data

**How?**
- Event saved BEFORE processing
- Status updated AFTER processing
- Never delete events (only archive)

### Decision 3: Timeout Poller Service
**Why?**
- Prevent infinite waits if event never arrives
- Clean up stale data
- Fail gracefully with error message

**How?**
- Background service polls every 10s
- Finds expired waiting steps: `timeout_at <= NOW()`
- Marks as TIMEOUT
- Notifies workflow to fail

### Decision 4: Event Type + Correlation ID
**Why?**
- **Event Type**: Multiple different events; need to know which event we're waiting for
- **Correlation ID**: Link event to business entity (order_123, customer_456, etc.)

**How?**
- Correlation ID persisted with both Event and used for query filtering

---

## 7. IMPLEMENTATION DETAILS: Code Walkthrough

### WaitForEventStepHandler Execution
```java
@Override
public StepResult execute(WorkflowStep step, StepContext context, Object executionContext) {
    // 1. Extract configuration from step definition
    Map<String, Object> config = step.getConfig();
    String eventType = (String) config.get("eventType");  // "PaymentReceived"
    long timeoutSeconds = (long) config.get("timeoutSeconds");  // 3600
    
    // 2. Get execution ID from ExecutionContext
    ExecutionContext execCtx = (ExecutionContext) executionContext;
    String executionId = execCtx.getExecutionId();  // "exec_123"
    
    // 3. Save WaitingStep to database (CRITICAL: This persists the wait)
    long timeoutMs = timeoutSeconds * 1000;
    eventRepository.saveWaitingStep(
        Long.parseLong(executionId),
        step.getStepId(),
        eventType,
        timeoutMs
    );
    
    // 4. Return success (step completes, workflow pauses at next step)
    Map<String, Object> output = new HashMap<>();
    output.put("eventType", eventType);
    output.put("waitingStepId", step.getStepId());
    return StepResult.success(output);
}
```

### EventTimeoutPoller Execution
```java
private void pollExpiredWaitingSteps() {
    // 1. Query all expired waiting steps
    List<WaitingStep> expiredSteps = 
        eventRepository.getExpiredWaitingSteps();  // timeout_at <= NOW()
    
    if (expiredSteps.isEmpty()) return;  // Nothing to do
    
    // 2. For each expired step
    for (WaitingStep waitingStep : expiredSteps) {
        try {
            // 3. Remove the waiting record (cleanup)
            eventRepository.removeWaitingStep(
                waitingStep.getExecutionId(),
                waitingStep.getStepId()
            );
            
            // 4. Mark event as TIMEOUT
            eventRepository.updateEventStatus(
                waitingStep.getEventId(),
                EventStatus.TIMEOUT
            );
            
            // 5. Notify workflow of timeout (can trigger DLQ, retry, etc.)
            log.warn("Timeout for execution {} step {}",
                waitingStep.getExecutionId(),
                waitingStep.getStepId());
            
        } catch (Exception e) {
            log.error("Error processing timeout", e);
        }
    }
}
```

### Event Arrival Handler (Pseudocode)
```java
@PostMapping("/webhook/events")
public ResponseEntity<?> handleEvent(@RequestBody EventPayload payload) {
    // 1. Create and save event
    Event event = Event.builder()
        .id(UUID.randomUUID().toString())
        .type(payload.getType())
        .payload(payload.getPayload())
        .correlationId(payload.getCorrelationId())
        .status(EventStatus.PENDING)
        .timestamp(Instant.now())
        .source(payload.getSource())
        .build();
    
    eventRepository.saveEvent(event);
    
    // 2. Find waiting workflows
    List<WaitingStep> waitingSteps = 
        eventRepository.getWaitingStepsForEvent(event.getType());
    
    // 3. Resume matching workflows
    for (WaitingStep step : waitingSteps) {
        // 4. Store event data in ExecutionContext
        ExecutionContext context = contextManager.loadOrCreateContext(
            step.getExecutionId().toString()
        );
        context.setStateValue(
            "event_" + event.getType() + "_payload",
            event.getPayload()
        );
        contextManager.saveContextWithRetry(context);
        
        // 5. Resume workflow
        workflowEngine.continueWorkflowExecution(
            step.getExecutionId().toString()
        );
        
        // 6. Mark event as processed
        eventRepository.markEventProcessed(
            event.getId(),
            step.getExecutionId().toString()
        );
    }
    
    return ResponseEntity.ok("Event processed");
}
```

---

## 8. TESTING STRATEGY

### Unit Tests (WaitForEventStepHandler)
- Extract config correctly
- Create WaitingStep in DB
- Handle missing config gracefully
- Handle timeout values correctly

### Unit Tests (EventTimeoutPoller)
- Find expired waiting steps
- Mark as TIMEOUT
- Remove stale records
- Handle errors gracefully

### Integration Tests (End-to-End)
- Workflow starts
- Reaches wait step
- WaitingStep persisted
- External event arrives
- Event persisted
- Workflow resumes
- Event data available to next step
- Workflow completes

### Timeout Tests
- Workflow waits
- Timeout expires
- Workflow marked as TIMEOUT
- Proper cleanup

---

## 9. BENEFITS SUMMARY

| Aspect | Traditional | Event-Driven |
|--------|-------------|--------------|
| **Resource Usage** | 1 thread per waiting workflow | Database rows (negligible) |
| **Scalability** | 100 concurrent waits | 100,000 concurrent waits |
| **Memory/Execution** | 1MB per workflow | ~100 bytes per workflow |
| **Responsiveness** | Polling (slow) | Immediate on event arrival |
| **Audit Trail** | No | Complete event history |
| **External Integration** | Endpoint polling | Webhook events |
| **Failure Recovery** | Lost if process dies | Persisted in DB |

---

## 10. NEXT STEPS

1. **Phase 2 Integration Tests** - End-to-end workflow testing
2. **Event Routing Engine** - Smart routing based on filters
3. **Event Replay** - Replay events for workflow recovery
4. **Dead Letter Queue** - Failed events go to DLQ for manual intervention
5. **Event Analytics** - Dashboard showing event flow
