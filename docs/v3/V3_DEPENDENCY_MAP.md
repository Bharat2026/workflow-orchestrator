# V3 Implementation Dependency Map & Quick Reference

## 🎯 TL;DR (The Short Version)

**CRITICAL FINDING**: You have **TWO HIDDEN BLOCKERS** before following the published V3 roadmap:

1. **DAG + Parallel aren't fully validated** (marked complete but not hardened)
2. **Execution Context doesn't exist yet** (partial - step outputs exist but no shared workflow context)

**MY RECOMMENDATION**: 

```
Week 1: Validate DAG + Parallel
Week 2: Build Execution Context (KEYSTONE)
Week 3: Plugin System + Conditional Branching
Week 4+: Event-Driven, Cron, Scaling
```

---

## 📊 Dependency Graph (Visual)

```
┌─────────────────────────────────────────────────────────────────┐
│                    V3 FEATURES MAP                              │
├─────────────────────────────────────────────────────────────────┤
│                                                                 │
│  FOUNDATION (Must Be Solid)                                    │
│  ↓                                                              │
│  [✅ DAG] [✅ Parallel] ← Need HARDENING                         │
│  ↓                                                              │
│  [❌ Execution Context] ← **BLOCKER FOR EVERYTHING**            │
│                                                                 │
│  ENABLERS (Depend on Context)                                  │
│  ↓                                                              │
│  [❌ Plugin System] ← Enables specialized steps                │
│  [❌ Conditional Branching] ← Needs Context                    │
│  [❌ Expressions] ← Evaluates Context                          │
│                                                                 │
│  ASYNC FEATURES (Depend on Context)                            │
│  ↓                                                              │
│  [❌ Event-Driven] ← Events carry Context payloads             │
│  [❌ Cron/Timer] ← Can read Context to decide                  │
│                                                                 │
│  PRODUCTION (Depend on Async)                                  │
│  ↓                                                              │
│  [❌ Distributed Workers] ← Isolated Feature                   │
│  [❌ Leader Election] ← Advanced HA                            │
│                                                                 │
│  NICE-TO-HAVE (Can Do Anytime)                                 │
│  ↓                                                              │
│  [❌ Dashboard/UI]                                              │
│  [❌ Multi-Tenancy]                                             │
│  [❌ Rate Limiting]                                             │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
```

---

## ✅ What's Already Done (Don't Redo)

| Feature | Status | What Exists | What's Missing |
|---------|--------|------------|-----------------|
| DAG | 80% | `dependsOn` field, `DagHelper`, cycle detection | Comprehensive testing, retry/DLQ integration |
| Parallel | 80% | Thread pool, `ExecutorService` | Scale testing, thread-safety hardening |
| Step Outputs | 90% | `StepExecution.output`, captured in engine | Database persistence, context versioning |
| Retries | 100% | Complete | N/A |
| DLQ | 100% | Complete | N/A |
| Observability | 100% | Listeners, logging, metrics | N/A |
| Worker Polling | 100% | Safe locking, heartbeat | N/A |

---

## ⚠️ What Needs IMMEDIATE Work

### (Week 1) Hardening DAG + Parallel 

**Tests to Add**:
```java
✓ test_diamondPatternWithParallelBranches
✓ test_retryFailedStepInMiddleOfDag
✓ test_dlqReplayInDagContext
✓ test_listenerEventsFireCorrectlyInDag
✓ test_parallelStepsUnderLoad_100Concurrent
✓ test_crashRecoveryWithActiveParallelSteps
✓ test_optimisticLockingWithParallelUpdates
```

**Expected Time**: 2-3 days

---

### (Week 2+) BUILD EXECUTION CONTEXT (CRITICAL)

**What to Build**:
```java
class WorkflowContext {
  Map<String, Object> state;          // Shared mutable state
  Map<String, Object> stepResults;    // Step outputs (immutable view)
  Map<String, Instant> timestamps;    // When each completed
  long version;                        // Optimistic versioning
}
```

**Database**: Add `workflow_context` table
```sql
CREATE TABLE workflow_context (
  execution_id VARCHAR PRIMARY KEY,
  context_json JSON NOT NULL,
  context_version BIGINT NOT NULL,
  max_version BIGINT,
  created_at TIMESTAMP,
  updated_at TIMESTAMP
);
```

**API**:
```java
// StepExecutor receives context
StepResult execute(StepContext context, WorkflowContext workflow);

// Steps write results back
workflow.setStepOutput(stepId, result);
workflow.setContextValue("key", value);

// Persistence layer
executionRepository.saveWorkflowContext(execution, context);
```

**Why This Is Critical**:
- Conditional branching NEEDS this to evaluate conditions
- Event-driven workflows NEED this for payloads
- Parallel steps NEED this for data exchange
- DAG workflows NEED this for dependency data flow

**Expected Time**: 4-5 days

---

## 🚦 What You CAN'T Start Yet (Depends on Context)

- **Conditional Branching** → Needs context to evaluate expressions
- **Event-Driven** → Needs context for event payloads
- **Plugin System** → Needs formalized step interface that uses context
- **Cron Tasks** → Can start simple but needs context for advanced scenarios

---

## 📋 Checklist: Before Starting V3 Implementation

- [ ] Read `V3_IMPLEMENTATION_STRATEGY.md` (created for you)
- [ ] Review the Dependency Graph above
- [ ] Answer these questions:
  - [ ] Timeline: Hard deadline or phased?
  - [ ] Expressions: JEXL, GraalVM, or custom?
  - [ ] Events: Database only or message broker?
  - [ ] Dashboard: Build or buy?
- [ ] Set up branch/PR strategy
- [ ] Schedule Phase 1 kickoff

---

## 🎬 Ready to Start Phase 1?

If yes:
1. Create spike branch: `feature/v3-phase1-validation`
2. Start with DAG test suite (see test list above)
3. Document findings in `decisions.md`
4. Update `Features.md` as you go
5. Keep `Roadmap.md` synchronized

If no:
- Questions? Ask them now
- Concerns? Raise them
- Timeline shifts? Update plan

---

## 📚 Related Documentation

- **V3_IMPLEMENTATION_STRATEGY.md** - Full detailed strategy
- **Features.md** - Current feature status
- **Roadmap.md** - Original published roadmap  
- **ARCHITECTURE.md** - System design
- **decisions.md** - Why decisions were made
- **ADR-*.md** - Previous architectural decisions

