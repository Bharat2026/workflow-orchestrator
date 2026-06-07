# V3 Phase 1: DAG + Parallel Validation — Action Plan

**Timeline**: Week of March 15-22, 2026 (5 business days)  
**Objective**: Harden DAG and Parallel execution until production-ready  
**Owner**: Development Team  
**Status**: READY TO START

---

## 📋 Day-by-Day Breakdown

### Day 1 (Monday, Mar 15)

**Goal**: Set up test suite and identify gaps

**Tasks**:
- [ ] Create branch: `feature/v3-phase1-dag-parallel-validation`
- [ ] Review existing DAG tests in `DurableWorkflowEngineDagTest`
- [ ] Document what tests exist vs. what's missing
- [ ] List all edge cases:
  - [ ] Diamond patterns (fork and join)
  - [ ] Multiple independent branches
  - [ ] Retry in middle of DAG
  - [ ] Step failure in DAG
  - [ ] Circular dependency detection
  - [ ] Crash recovery with active parallel steps

**Deliverable**: Test gap analysis document

---

### Day 2 (Tuesday, Mar 16)

**Goal**: Write comprehensive DAG tests

**Tests to Add** (See test names below):

```java
// In DurableWorkflowEngineDagTest.java

// 1. Linear Execution (sanity check)
test_linearDag_executesSequentially
test_linearDag_withRetry_resumesCorrectly

// 2. Fork/Branch Pattern (1 → N)
test_forkPattern_bothBranchesExecute
test_forkPattern_parentWaitsForBoth

// 3. Diamond Join (N → 1)
test_diamondJoin_waitsForAll
test_diamondJoin_oneFailureBlocksJoin

// 4. Complex DAG (multiple forks/joins)
test_complexDag_correctTopoOrder
test_complexDag_failureHandling

// 5. Cycle Detection
test_cycles_rejectedAtRegistration
test_selfLoop_rejected

// 6. Retry + DAG
test_failedStepInDag_canRetry
test_retryDoesNotBreakDagDependencies

// 7. Parallelism (multiple steps RUNNING)
test_parallelSteps_executeSimultaneously
test_parallelSteps_respectMaxConcurrency

// 8. Crash Recovery (hard restart during execution)
test_crashDuringParallelExecution_recoversCorrectly
test_parallelLocks_clearedOnRestart
```

**Effort**: Full day of test writing

---

### Day 3 (Wednesday, Mar 17)

**Goal**: Fix bugs revealed by tests

**Common Issues to Watch For**:
- Deadlocks in optimistic locking with parallel updates
- Race conditions in `activeStepIds` management
- Retry not working correctly in DAG context
- DLQ entries not being created for failed DAG steps
- `completed_at` not being set correctly in DAG scenarios

**Process**:
1. Run all new tests → capture failures
2. Debug each failure
3. Fix in engine or persistence layer
4. Re-run tests until green

**Deliverable**: All DAG tests passing

---

### Day 4 (Thursday, Mar 18)

**Goal**: Verify integration with existing V1/V2 features

**Cross-Feature Tests**:
```java
// Listeners work with DAG
test_dagExecution_firesListenerEventsForEachStep

// Observability works with DAG
test_dagExecution_createsAuditLogsCorrectly
test_parallelExecution_metricsAreAccurate

// Retry policies work with DAG
test_dagExecution_respectsRetryPolicies
test_parallelRetry_doesNotBreakActive

// DLQ works with DAG
test_failedStepInDag_movesToDlq
test_dlqReplay_restartsDagCorrectly

// Idempotency works with DAG
test_dagExecution_withIdempotencyKey_isIdempotent

// Timeouts work with DAG
test_parallelStep_withTimeout_failsGracefully
```

**Deliverable**: Cross-feature integration tests passing

---

### Day 5 (Friday, Mar 19)

**Goal**: Documentation + performance validation

**Performance Tests**:
```java
// Load testing
test_100ConcurrentSteps_noDataCorruption
test_optimisticLockingUnderLoad_noLostUpdates
test_parallelStepsWithRetry_underLoad

// Reports
- How many steps can run in parallel? (Max concurrency limit)
- What's the latency impact of DAG complexity?
- Lock contention under high concurrency?
```

**Documentation**:
- [ ] Update `Features.md`: Mark DAG + Parallel as "Production Ready"
- [ ] Add performance benchmarks to ADR (if creating new one)
- [ ] Document any discovered limitations
- [ ] Add examples to `docs/v3/Features.md` (if not already there)

**Deliverable**: Phase 1 completion report with benchmarks

---

## 📝 Test Template

Use this template for new tests:

```java
@Test
void test_dagPatternName_expectedBehavior() {
    // 1. SETUP: Create workflow with DAG
    WorkflowStep stepA = new WorkflowStep("A", "SimpleStep");
    WorkflowStep stepB = new WorkflowStep("B", "SimpleStep", List.of("A"));
    WorkflowStep stepC = new WorkflowStep("C", "SimpleStep", List.of("A"));
    WorkflowStep stepD = new WorkflowStep("D", "SimpleStep", List.of("B", "C"));
    
    WorkflowDefinition definition = new WorkflowDefinition(
        "diamond-workflow",
        List.of(stepA, stepB, stepC, stepD),
        List.of(),  // transitions (empty for DAG)
        "A"
    );

    // 2. ACT: Start execution
    WorkflowExecution execution = engine.start(definition);
    
    // Run steps
    engine.executeNextStep(definition, execution);
    // ... more executions
    
    // 3. ASSERT: Verify expected state
    WorkflowExecution final = repository.findWorkflowExecution(execution.getExecutionId()).get();
    
    assertEquals(WorkflowStatus.COMPLETED, final.getStatus());
    assertEquals(4, final.getStepExecutions().size());
    assertTrue(final.getStepExecutions().stream()
        .allMatch(se -> se.getStatus() == ExecutionStatus.COMPLETED));
}
```

---

## 🛠️ Debugging Tips

### If Tests Fail with Deadlock:
```
→ Usually: Pessimistic lock held too long
→ Check: WorkflowPoller lock acquisition + release
→ Solution: Add timeouts to lock acquisition
```

### If Tests Fail with "Completed steps changing status":
```
→ Usually: Retry logic re-running already-completed steps
→ Check: Step status check BEFORE execution
→ Solution: `if (status == COMPLETED) return` early
```

### If Tests Fail with "ActiveStepIds inconsistent":
```
→ Usually: Threading issue in parallel execution
→ Check: ConcurrentHashMap or synchronization
→ Solution: Add synchronized blocks around activeStepIds updates
```

---

## 📊 Success Criteria

- ✅ All DAG tests pass (linear, fork, join, diamond, complex)
- ✅ All cycle detection tests pass
- ✅ All cross-feature tests pass (DLQ, Observers, Retry, etc.)
- ✅ Performance tests show <5% latency overhead vs V2
- ✅ No data corruption under 100 concurrent stress test
- ✅ Features.md updated
- ✅ All changes merged to `main` with PR review

---

## 📚 Reference Resources

**Existing Code**:
- [DurableWorkflowEngineTest](file:///c%3A/Users/BHARA/Desktop/workflow-orchestrator/workflow-runtime/src/test/java/com/bharatkrishna/workfloworchestrator/runtime/service/DurableWorkflowEngineTest.java)
- [DagHelper](file:///c%3A/Users/BHARA/Desktop/workflow-orchestrator/workflow-engine/src/main/java/com/bharatkrishna/workfloworchestrator/core/util/DagHelper.java)
- [DurableWorkflowEngine](file:///c%3A/Users/BHARA/Desktop/workflow-orchestrator/workflow-runtime/src/main/java/com/bharatkrishna/workfloworchestrator/runtime/service/DurableWorkflowEngine.java)

**Documentation**:
- [Features.md](docs/v3/Features.md) — Current V3 status
- [ARCHITECTURE_V1.md](docs/ARCHITECTURE_V1.md) — Persistence model
- [ADR-001: Durable Execution Engine](docs/adr/ADR-001-durable-execution-engine.md)

---

## 🚀 How to Execute

1. **Monday AM**: Create branch, review existing tests
2. **Monday PM - Tuesday**: Write all new tests (expect ~50% to fail)
3. **Wednesday**: Debug and fix failures one by one
4. **Thursday**: Cross-feature validation
5. **Friday**: Performance testing + documentation
6. **Friday PM**: Create PR, request review

---

## ⚠️ Known Issues to Watch

Based on code review, watch for:
- [ ] `activeStepIds` management under concurrent updates (potential race condition)
- [ ] Lock expiration logic during parallel execution (may not clean up properly)
- [ ] Listener errors not being caught (could crash engine)
- [ ] Context object not being passed to retry path (data loss)

---

## ✅ Phase 1 Complete Checklist

- [ ] All DAG tests green
- [ ] All parallel tests green
- [ ] All cross-feature tests green
- [ ] Performance benchmarks documented
- [ ] Features.md updated
- [ ] decisions.md updated
- [ ] PR merged to main
- [ ] Phase 1 report generated

**Once Complete**: Phase 2 (Execution Context) begins immediately

