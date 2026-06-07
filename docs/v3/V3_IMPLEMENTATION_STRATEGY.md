# V3 Implementation Strategy & Prerequisites Analysis

**Date**: March 15, 2026  
**Status**: Strategic Planning Phase  
**Owner**: Development Team

---

## Executive Summary

**Current State**: V1 & V2 are production-ready. DAG and Parallel execution are structurally implemented but **not fully validated**. 

**Key Finding**: The **Execution Context/Data Flow Engine (V3.4)** is the **CRITICAL PREREQUISITE** that all other V3 features depend on.

**Recommendation**: Follow a **dependency-first approach** rather than a "feature-by-feature" approach.

---

## Current Implementation Status (Real Assessment)

### ✅ Fully Complete & Tested
- **V2 Features**: Persistence, Retries, DLQ, Observability, Worker Polling, Crash Recovery
- **Basic DAG Structure**: `WorkflowStep.dependsOn` field exists
- **Cycle Detection**: `DagHelper.validateDag()` implemented
- **Step Output Capture**: `StepExecution.output` (Map<String, Object>) exists
- **Execution Context Reading**: `WorkflowExecution.getStepOutput(stepId)` exists

### ⚠️ Partially Complete (Needs Hardening)
- **DAG Execution**: Logic exists but **NOT fully integrated** with retry/DLQ/listeners
- **Parallel Execution**: Thread pool exists but **NOT validated for thread-safety** at scale
- **Step Output Persistence**: Outputs captured but **unclear if fully persisted to database**
- **Data Flow**: Outputs passed between steps but **no formal "execution context" API**

### ❌ Not Implemented
- **Shared Workflow-Level Execution Context**: No centralized JSON state object
- **Context Versioning**: No tracking of context changes over time
- **Conditional Expression Engine**: No way to branch on context values
- **Event-Driven Wait/Resume**: No event table or integration
- **Cron Scheduling**: No scheduler integration
- **Distributed Leader Election**: No HA/multi-instance coordination
- **Plugin System Formalization**: No registry or discovery mechanism
- **Dashboard/UI**: No visualization or operational console

---

## The Dependency Chain Explained

```
DAG (V3.1) + Parallel (V3.2)
          ↓
Execution Context (V3.4) ← CRITICAL BLOCKER
          ↓
Conditional Branching (V3.3) ← Depends on context for decisions
          ↓
Event-Driven Triggers (V3.5) ← Depends on context for payloads
          ↓
Advanced Features (V3.6+)
```

### Why This Matters:

1. **Conditional Branching needs context**: How do you decide which step to run next without accessing step outputs?
   - Example: `if (user.creditScore > 750) → FastApproval else → ManualReview`
   - This REQUIRES reading context from previous steps.

2. **Event-driven workflows need context**: Events carry payloads.
   - Example: `OrderPlaced event carries {orderId, amount}` 
   - Next step needs to read this context to process the order.

3. **DAG needs solid context for data flow**: In parallel branches, steps need to exchange data.
   - Example: Step A and B run in parallel, Step C joins and needs output from both.
   - C needs a way to fetch A.output and B.output from context.

4. **Plugin System enables flexibility**: Before building specialized step types (HTTP, DB, Script), you need a plugin architecture.
   - Otherwise, you'll keep modifying core code.

---

## Critical Prerequisites (Must Do FIRST)

### 1. **Complete & Validate V3.1 (DAG) + V3.2 (Parallel)**
- [ ] Write integration tests for DAG execution (diamond patterns, cycles)
- [ ] Verify retry logic works with DAG (failed step in middle doesn't break DAG)
- [ ] Verify DLQ works with DAG (failed step can be replayed)
- [ ] Verify listeners fire correctly for each step in DAG
- [ ] Benchmark parallel execution under load
- [ ] Test crash recovery with in-flight parallel steps

**Why First?** These are the architectural foundation. If they're broken, everything else fails.

**Effort**: 2-3 days of hardening + testing.

---

### 2. **Build Execution Context Data Flow Engine (V3.4)** ← **THIS IS THE KEYSTONE**
- [ ] Design a formal `WorkflowContext` object:
  ```java
  class WorkflowContext {
    Map<String, Object> state;        // Shared mutable state
    Map<String, Object> stepResults;  // Read-only step outputs
    Map<String, Instant> timestamps;  // Track when each step completed
    long version;                      // For optimistic concurrency
  }
  ```
- [ ] Add database schema to persist context as JSON BLOB
- [ ] Implement context versioning (prevent lost updates)
- [ ] Add context size limits (e.g., max 10MB per workflow)
- [ ] Implement context read/write API:
  ```java
  WorkflowContext getContext();
  void setContextValue(String key, Object value);
  Object getContextValue(String key);
  ```
- [ ] Update `DurableWorkflowEngine` to:
  - Load context before step execution
  - Pass context to `StepExecutor`
  - Capture step output → save to context
  - Persist context after each step

**Why Second?** This enables all downstream features. No point building conditional logic if you can't access data.

**Effort**: 4-5 days (design + implementation + testing).

---

### 3. **Implement Plugin System Formalization (V3.10)** ← **ENABLES EXTENSIBILITY**
- [ ] Create `StepExecutorFactory` interface:
  ```java
  interface StepExecutorRegistry {
    StepExecutor getExecutor(String stepType);
    void register(String type, StepExecutor executor);
  }
  ```
- [ ] Implement built-in step types:
  - **SimpleStep**: Synchronous execution (already exists)
  - **HttpStep**: Call external API
  - **ScriptStep**: Execute JavaScript/Groovy inline
  - **WaitStep**: Pause for duration or event
  - **ChoiceStep**: Conditional branching
  - **SubWorkflowStep**: Invoke child workflow
- [ ] Add plugin discovery (classpath scanning for `@WorkflowStepType` annotation)
- [ ] Update configuration to enable/disable plugins

**Why Third?** Once context works, you can build **specialized step types** that use context effectively. Without extensibility, you'll bloat the core engine.

**Effort**: 3-4 days.

---

## Recommended V3 Implementation Order (Detailed)

### **Phase 1: Foundation Validation (Week 1)**
1. **Validate DAG + Parallel** (Day 1-2)
   - Add comprehensive integration tests
   - Fix any broken interactions with retry/DLQ/listeners
   - Document any limitations or edge cases

2. **Build Execution Context** (Day 3-5)
   - Design schema
   - Implement persistence
   - Add APIs

**Deliverables**: 
- Hardened DAG/Parallel test suite
- WorkflowContext proto working with simple data flow

---

### **Phase 2: Feature Enablers (Week 2)**
3. **Formalize Plugin System** (Day 6-8)
   - Create factory + registry
   - Implement 2-3 built-in plugins (HTTP, Script, Wait)
   - Update `CompositeStepExecutor` to use new registry

4. **Implement Conditional Branching (V3.3)** (Day 8-9)
   - Create simple expression evaluator (e.g., JEXL or GraalVM)
   - Add `ChoiceStep` executor
   - Test with context-based conditions

**Deliverables**:
- Pluggable step system working
- Conditional workflows executing correctly

---

### **Phase 3: Async Patterns (Week 3)**
5. **Event-Driven Wait/Resume (V3.5)** (Day 10-12)
   - Add `events` table to database
   - Create `WaitStep` executor
   - Implement webhook/API to resume on event
   - Test end-to-end with context payloads

6. **Simple Timer Support (V3.6 partial)** (Day 12-13)
   - Add `TimerStep` executor
   - Support delayed resume

**Deliverables**:
- Workflows can wait for external events
- Context payloads flowing through event workflows

---

### **Phase 4: Production Features (Week 4)**
7. **Distributed Worker Scaling** (Day 14-16)
   - Validate multi-instance `WorkflowPoller` doesn't create duplicates
   - Add optional leader election (if needed)
   - Test HA failover

8. **Cron Scheduling** (Day 16-17)
   - Add `CronTriggerService`
   - Integrate with `WorkflowPoller`
   - Test recurring workflows

**Deliverables**:
- Multi-instance workers stable
- Cron-triggered workflows working

---

### **Phase 5: Observability (Week 5+)**
9. **Dashboard/UI** (Day 18+)
   - Build React frontend
   - Real-time workflow visualization (DAG graph)
   - Step status, retry actions, DLQ management
   - Execution timeline

**Deliverables**:
- Full operational console

---

### **Phase 6: Enterprise Features (As Needed)**
10. **Multi-Tenancy** (Day 25+)
    - Add `tenantId` to all entities
    - Implement tenant isolation
    - Tenant-based rate limits

---

## What NOT To Do (Avoid These Traps)

❌ **Don't start with UI first** → You'll need stable backend features first  
❌ **Don't implement Event system before Execution Context** → Events need payloads (data)  
❌ **Don't build Cron before Event system** → Cron triggers are just a events  
❌ **Don't do Multi-Tenancy too early** → Focus on single-tenant stability first  
❌ **Don't build everything at once** → Break into 1-2 day PRs, ship incrementally  

---

## Documentation Updates Required (At Each Phase)

For **every feature**, maintain these docs:

- **Features.md**: Add `### Feature Name` section with capabilities
- **decisions.md**: Record WHY you made architectural choices
- **API.md**: Document new endpoints  
- **ARCHITECTURE.md**: Update diagrams if topology changes
- **ADR files**: One ADR per major decision
- **Integration tests**: Living documentation of expected behavior

---

## Success Criteria

- ✅ All DAG tests pass with complex patterns (diamond join, multiple branches)
- ✅ Parallel execution stress test: 100 concurrent steps, zero data corruption
- ✅ Execution Context persists and recovers after crash
- ✅ Conditional workflows branch correctly based on context
- ✅ Event workflows resume with data payloads intact
- ✅ Multi-instance workers don't duplicate picks
- ✅ Dashboard shows real-time execution graphs
- ✅ No data loss under failure scenarios

---

## Resource Estimate

| Phase | Duration | Team Size |
|-------|----------|-----------|
| Phase 1 (Validation) | 1 week | 1-2 devs |
| Phase 2 (Enablers) | 1 week | 1-2 devs |
| Phase 3 (Async) | 1 week | 2 devs |
| Phase 4 (Production) | 1 week | 2 devs |
| Phase 5 (UI) | 2 weeks | 1-2 devs (frontend) |
| **Total** | **~6 weeks** | Avg 2 devs |

---

## Next Steps

1. **Review & Approve** this strategy with team
2. **Kick off Phase 1** (Validation) this week
3. **Update docs** as work progresses (see template below)
4. **Ship incrementally** via PRs (1-2 days per PR)
5. **Communicate blockers** early

---

## Questions to Answer Before Starting

- [ ] Do we need multi-tenancy from day 1, or later?
- [ ] What expression language for conditionals? (JEXL, GraalVM, homegrown?)
- [ ] Event storage: database only, or also Kafka/RabbitMQ?
- [ ] Dashboard: in-house React, or use off-the-shelf (e.g., Grafana)?
- [ ] Timeline: Hard deadline or phased delivery?

