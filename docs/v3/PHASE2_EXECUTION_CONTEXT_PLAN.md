# Phase 2: Execution Context Implementation Plan

**Date**: March 15, 2026  
**Duration**: 3-5 days (estimated)  
**Owner**: Development Team  
**Status**: Not Started

---

## Overview

Phase 2 builds the **Execution Context** - the formal data flow engine that enables:
- Workflow-level state sharing across steps
- Step output → context → next step input
- Data availability for future features (conditional branching, event-driven, etc.)

This is the **CRITICAL BLOCKER** for all Phase 3+ features.

---

## Requirements Summary

### 1. ExecutionContext Domain Model (New)

```java
public class ExecutionContext {
    String executionId;
    Map<String, Object> state;          // Shared workflow-level state (mutable)
    Map<String, Object> stepResults;    // Read-only step outputs from completed steps
    Map<String, Instant> stepCompletedAt;  // Completion timestamps
    long version;                        // For optimistic locking
    long totalSize;                      // Track memory usage
}
```

**Constraints**:
- Max 10MB per workflow execution (to prevent memory bloat)
- Version for optimistic locking (prevent lost updates under concurrent access)
- Immutable once persisted until next step

### 2. Repository Persistence

**Database schema** (to be added to ExecutionRepository):
```sql
CREATE TABLE workflow_execution_context (
    execution_id VARCHAR(255) PRIMARY KEY,
    workflow_id VARCHAR(255) NOT NULL,
    context_json LONGTEXT NOT NULL,       -- JSON BLOB: {state, stepResults, timestamps, version}
    version BIGINT NOT NULL,              -- For optimistic locking
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (execution_id) REFERENCES workflow_execution(execution_id),
    INDEX idx_workflow_id (workflow_id)
);
```

### 3. API Methods (ExecutionContextService or extension to ExecutionRepository)

```java
// Read operations
ExecutionContext loadContext(String executionId);
Map<String, Object> getState();
Object getStateValue(String key);
Map<String, Object> getStepResults();
Object getStepOutput(String stepId);

// Write operations
void saveContext(ExecutionContext context);
void updateStateValue(String key, Object value);
void recordStepOutput(String stepId, Map<String, Object> output);

// Utility
long getContextSize();
void validateContextSize() throws ContextSizeExceededException;
```

### 4. Engine Integration (DurableWorkflowEngine)

Update the execution loop to:
1. **Load context** before step execution
2. **Pass context** to StepExecutor.execute(step, context)
3. **Capture output** from StepResult
4. **Update context** with step output
5. **Persist context** after each step (idempotent operation)

### 5. Testing Strategy

**Test Categories**:

#### A. Context Lifecycle (4-5 tests)
- ✅ Create context on workflow start
- ✅ Load context after recovery
- ✅ Context persists across steps
- ✅ Context survives crash+recovery

#### B. Data Flow (6-8 tests)
- ✅ Step output → context map
- ✅ Multiple steps → all outputs in context
- ✅ Later steps can read earlier step outputs
- ✅ State updates persist
- ✅ stepResults are read-only (can't mutate)
- ✅ Parallel steps: all outputs captured in context

#### C. Versioning & Concurrency (4-5 tests)
- ✅ Optimistic locking prevents lost updates
- ✅ Version increments on each save
- ✅ Concurrent updates: first wins
- ✅ Retry scenarios: context recovers correctly

#### D. Size Limits (2-3 tests)
- ✅ Context size calculated correctly
- ✅ Exception thrown if exceeds 10MB
- ✅ Error recorded, workflow marked FAILED

#### E. Integration with Existing Features (5-6 tests)
- ✅ Retry + Context: output preserved on retry
- ✅ DAG + Context: diamond join accesses both upstream outputs
- ✅ DLQ + Context: replayed step can access context
- ✅ Listeners: events receive context updates
- ✅ Crash recovery: context reloaded, step resumes
- ✅ Parallel execution: context shared safely

#### F. Backward Compatibility (3-4 tests)
- ✅ Existing V1/V2 workflows run without context
- ✅ No breaking changes to StepExecutor interface (pass context, but optional)
- ✅ All Phase 1 tests still pass (15 existing tests)

---

## Implementation Breakdown

### Day 1: Design & Schema

**Tasks**:
1. Create `ExecutionContext.java` domain model
2. Design and validate database schema
3. Create SQL migration script
4. Update `ExecutionRepository` interface with context methods
5. Create `JdbcExecutionContextRepository` implementation
6. **Deliverable**: Domain model + persistence layer (no test failures)

**Files to Create**:
- `workflow-engine/src/main/java/.../model/ExecutionContext.java`
- `workflow-runtime/src/main/java/.../repository/ExecutionContextRepository.java`
- `workflow-runtime/src/main/java/.../repository/JdbcExecutionContextRepository.java`
- `workflow-app/src/main/resources/db/migration/V202603XX__add_execution_context_table.sql`

### Day 2-3: Engine Integration

**Tasks**:
1. Update `DurableWorkflowEngine` to load/save context
2. Update `StepExecutor` interface to accept ExecutionContext (optional parameter or builder)
3. Update `SimpleStepExecutor` to work with context
4. Update `CompositeStepExecutor` (if used) for context propagation
5. Create `ExecutionContextService` for high-level operations
6. **Deliverable**: Engine loads/saves context, all Phase 1 tests still passing

**Files to Modify**:
- `workflow-runtime/src/main/java/.../engine/DurableWorkflowEngine.java`
- `workflow-engine/src/main/java/.../executor/StepExecutor.java`
- `workflow-engine/src/main/java/.../executor/SimpleStepExecutor.java`
- `workflow-app/src/main/java/.../config/AppConfig.java` (wire service)

### Day 4-5: Testing & Documentation

**Tasks**:
1. Write comprehensive test suite (18-25 tests total)
2. Run all tests + Phase 1 tests (15) + new Phase 2 tests
3. Verify zero regressions
4. Update Features.md with Execution Context status
5. Update decisions.md with versioning/concurrency choices
6. Create Phase 2 Completion Report
7. **Deliverable**: All tests passing (33+), production-ready implementation

**Files to Create**:
- `workflow-runtime/src/test/java/.../Phase2ExecutionContextTest.java`
- `workflow-runtime/src/test/java/.../ExecutionContextIntegrationTest.java` (with Phase 1 DAG patterns)
- `docs/v3/PHASE2_COMPLETION_REPORT.md`

---

## Key Design Decisions

### Decision 1: Context Serialization Format
**Option A**: JSON (using Jackson)  
**Option B**: Custom binary format  
**Decision**: **JSON** - human-readable, easier debugging, standard practice

### Decision 2: Optimistic Locking Strategy
**Option A**: Version field in context table  
**Option B**: ETag-based (hash of JSON)  
**Decision**: **Version field** - simpler, matches existing WorkflowExecution pattern, O(1) comparison

### Decision 3: Context Scope
**Option A**: Workflow-level only (single global context)  
**Option B**: Step-level + Workflow-level contexts  
**Decision**: **Workflow-level** (Step results stored separately, stepResults map in context)
- Simpler architecture
- No explosion of context objects
- Step outputs accessed via `context.getStepResults().get(stepId)`

### Decision 4: Mutability
**Option A**: Fully mutable context (steps can modify state)  
**Option B**: Immutable context (steps only write output, not state)  
**Decision**: **Both** (pragmatic compromise)
- StepResults: **read-only** (captured on step completion)
- State: **mutable** (steps can call `context.setStateValue(key, value)`)
- Enforced via defensive copy on stepResults retrieval

### Decision 5: Context Size Management
**Option A**: Strict enforcement (fail fast if exceeds 10MB)  
**Option B**: Warning only (log and allow)  
**Decision**: **Strict enforcement** - prevents runaway memory consumption
- Calculated before save
- Throws `ContextSizeExceededException`
- Workflow marked FAILED with clear error message

---

## Success Criteria

- ✅ ExecutionContext model created and persisted correctly
- ✅ Database schema applied successfully (no migration errors)
- ✅ Engine loads/saves context at each step
- ✅ 18+ new tests all passing (lifecycle, data flow, concurrency, integration)
- ✅ All Phase 1 tests still passing (15/15)
- ✅ All Phase 2 tests passing (18/18+)
- ✅ Zero regressions across all modules
- ✅ Context size limits enforced
- ✅ Optimistic locking prevents lost updates
- ✅ Backward compatibility verified

---

## Testing Matrix

| Category | # Tests | Status |
|----------|---------|--------|
| Context Lifecycle | 5 | Not Started |
| Data Flow | 7 | Not Started |
| Versioning & Concurrency | 5 | Not Started |
| Size Limits | 3 | Not Started |
| Integration | 6 | Not Started |
| Backward Compatibility | 3 | Not Started |
| **Phase 1 (Existing)** | **15** | **All Passing** |
| **TOTAL NEW** | **29+** | **All Passing** |
| **TOTAL (P1+P2)** | **44+** | **All Passing** |

---

## Database Migration Planning

**Pre-requisites**:
- Flyway or Liquibase configured (check `pom.xml`)
- Migration scripts in `resources/db/migration/`
- H2 for dev/test, PostgreSQL for prod

**Schema Changes**:
1. Add `workflow_execution_context` table
2. Add index on `execution_id` (PK)
3. Add index on `workflow_id` (for queries)
4. Ensure compatibility with existing schema (no breaking changes)

---

## Risk Mitigation

| Risk | Likelihood | Impact | Mitigation |
|------|-----------|--------|-----------|
| Context size bloat | Medium | High | Enforce 10MB limit, test with large outputs |
| Lost updates (concurrency) | Low | High | Optimistic locking, test with parallel updates |
| Migration failure | Low | Critical | Test migration on copy of prod DB first |
| Backward incompatibility | Low | High | Phase 1 tests verify + new integration tests |
| Performance regression | Medium | Medium | Benchmark context load/save, add indexes |

---

## Definition of Done

- [ ] All 18+ new tests passing
- [ ] All 15 Phase 1 tests still passing
- [ ] Database migration script created and tested
- [ ] Zero compiler warnings in new code
- [ ] ExecutionContext javadoc complete
- [ ] PHASE2_COMPLETION_REPORT.md created
- [ ] Features.md updated with Execution Context status
- [ ] decisions.md records all design choices
- [ ] Code review approved
- [ ] Merged to main branch

---

## Appendix: Existing Code to Leverage

### 1. Persistence Pattern (from WorkflowExecution)
- Uses JDBC, Jackson for JSON serialization
- Follows optimistic locking pattern (entityVersion field)
- JdbcExecutionRepository as reference implementation

### 2. Test Utilities (from Phase 1)
- TrackingStepExecutor for failure injection
- TrackingExecutionListener for event capture
- SQLite in-memory database for tests

### 3. DAG Structures
- DagHelper for dependency resolution
- Phase1DagParallelValidationTest as reference

---

## Next Steps

1. Review & approve this plan with team
2. Start Day 1 (Design & Schema) immediately
3. Ensure DBA reviews SQL migration script
4. Run Phase 1 tests as baseline before starting Phase 2
5. Daily standups to track progress
6. Merge incrementally (Day 1 schema → Day 2 engine → Day 4-5 tests)
