# Phase 2 → Phase 3 Execution Strategy

**Status**: Phase 2 Day 1 Complete (Domain Model + Repository + 19/19 Tests Passing)  
**Next**: Phase 2 Days 2-5 (Engine Integration + Testing), then Phase 3 (Conditional Branching)

---

## Decision Framework

### Current State (Roadmap Analysis)
✅ **V3.1 - DAG Workflows**: Complete  
✅ **V3.2 - Parallel Step Execution**: Complete  
✅ **V3.4 - Execution Context**: Domain Model Complete (Phase 2 Day 1)  
⏳ **V3.3 - Conditional Branching**: Blocked (waiting for Phase 2 engine integration)  
❌ **Others**: Not started

### Strategic Decision: Complete Phase 2 First, Then Phase 3

**Why**:
1. Phase 2 foundation (ExecutionContext) is required for Phase 3 (Conditional Branching)
2. Phase 3 needs to READ from ExecutionContext to evaluate conditions
3. Must maintain backward compatibility with Phase 1 tests
4. All features built sequentially ensures code quality

**Path Forward**:
```
Phase 2 Days 2-5:
├─ Day 2: Engine Integration (DurableWorkflowEngine + StepExecutor)
├─ Day 3-4: Integration Testing (Phase 1 backward compat + Phase 2 flows)
└─ Day 5: Documentation (Features.md updates, decisions.md)

Phase 3 Days 1-5:
├─ Day 1: Expression Engine (Simple DSL for conditions)
├─ Day 2: Conditional Transitions (Workflow model updates)
├─ Day 3: Engine Updates (Evaluate conditions at runtime)
├─ Day 4: Integration Tests (DAG + Parallel + Context + Conditions)
└─ Day 5: Documentation
```

---

## Phase 2 Completion Plan (Days 2-5)

### Phase 2 Day 2: Engine Integration (Today - Priority 1)

**Objective**: Wire ExecutionContext into DurableWorkflowEngine

**Tasks**:

1. **Update DurableWorkflowEngine.executeNextStep()**
   ```java
   // Before: Step executes independently
   // After: Step executes with ExecutionContext
   
   ExecutionContext context = contextRepository.loadContext(executionId);
   // Pass context to step executor
   StepResult result = stepExecutor.execute(step, context);
   // Record step output in context
   context.recordStepOutput(step.getId(), result.getOutput());
   // Save updated context
   contextRepository.saveContext(context);
   ```

2. **Update StepExecutor Interface**
   - Add ExecutionContext parameter to execute() method
   - Ensure backward compatibility (optional parameter or overload)

3. **Update Step Implementations**
   - All step types (Http, Database, etc.) accept ExecutionContext
   - Read inputs from context.getState()
   - Write outputs to result object (gets recorded in context)

4. **Spring Wiring**
   - Register ExecutionContextRepository as @Bean in AppConfig
   - Inject into DurableWorkflowEngine

5. **Testing**: Unit tests for engine integration (5-10 new tests)

**Expected Files Modified**:
- `DurableWorkflowEngine.java` (add context load/save)
- `StepExecutor.java` (add context parameter)
- `HttpStepExecutor.java`, `DatabaseStepExecutor.java`, etc. (accept context)
- `AppConfig.java` (register repository bean)

**Expected Test Files**:
- `Phase2DurableWorkflowEngineIntegrationTest.java` (10+ tests)

---

### Phase 2 Days 3-4: Integration Testing (Priority 2)

**Objective**: Verify Phase 1 tests still pass + new Phase 2 flows work

**Tasks**:

1. **Backward Compatibility Verification**
   ```bash
   mvn -pl workflow-runtime test -Dtest=Phase1DagParallelValidationTest
   # Expected: 15/15 passing (no regression)
   ```

2. **Phase 2 Integration Tests**
   - ExecutionContext persists across steps
   - Step output flows into next step
   - Context recovers after restart
   - Parallel branches aggregate context
   - Size limits enforced in real workflows

3. **Cross-Feature Tests**
   ```
   DAG + Parallel + Context:
   ├─ Linear DAG with context
   ├─ Parallel steps sharing context
   ├─ Diamond pattern with context merging
   └─ Crash recovery with context restoration
   ```

**Expected Test Files**:
- `Phase2ExecutionContextIntegrationTest.java` (15+ tests)

---

### Phase 2 Day 5: Documentation (Priority 3)

**Tasks**:

1. **Update docs/v3/Features.md**
   - Mark V3.4 Execution Context as ✅ Complete
   - Update implementation status
   - Add usage examples

2. **Update docs/v3/decisions.md**
   - Versioning strategy: Version incremented on every save
   - Concurrency: Optimistic locking via version field
   - Serialization: JSON + ISO-8601 for Instant
   - Scope: Workflow-level context only

3. **Update docs/IMPLEMENTED_FEATURES.md**
   - Add Execution Context feature
   - Document how to use in workflow code

4. **Create PHASE2_COMPLETION_REPORT.md**
   - Summary of what was built
   - Test coverage metrics
   - Performance notes
   - Ready for production

---

## Phase 3: Conditional Branching (V3.3) Plan

**Objective**: Enable workflows to branch based on runtime conditions

**Example**:
```yaml
Step1_FetchOrder:
  next: EvaluateAmount

EvaluateAmount:  # Conditional decision node
  condition: "context.state.orderAmount > 1000"
  ifTrue: ManualApproval
  ifFalse: AutoProcess

ManualApproval:
  next: LogApproval

AutoProcess:
  next: LogApproval

LogApproval:
  next: null  # workflow complete
```

### Phase 3 Day 1: Expression Engine

**Build a lightweight expression evaluator**

```java
public class ExpressionEvaluator {
    public boolean evaluate(String expression, ExecutionContext context) {
        // Simple DSL: context.state.field > value
        // Evaluate against getState() from context
    }
}
```

**Supported Operations**:
- `context.state.field == value`
- `context.state.field > value`
- `context.state.field < value`
- `context.output.stepId.field == value`
- Logical AND/OR

**Testing**:
- Unit tests for expression parsing
- Unit tests for evaluation
- Edge cases (null values, type mismatches)

### Phase 3 Days 2-3: Workflow Model & Engine Updates

**Update WorkflowStep**:
```java
public class WorkflowStep {
    String id;
    String type;
    Map<String, Object> config;
    List<String> dependsOn;
    
    // NEW for V3.3
    ConditionalBranch conditionalBranch;  // Optional
}

public class ConditionalBranch {
    String condition;
    String ifTrueNext;
    String ifFalseNext;
}
```

**Update DurableWorkflowEngine**:
```java
// When step completes:
if (step.hasConditionalBranch()) {
    boolean result = expressionEvaluator.evaluate(condition, context);
    nextStepId = result ? ifTrueNext : ifFalseNext;
} else {
    nextStepId = determineNextStep(step);  // DAG logic
}
```

### Phase 3 Days 4-5: Testing & Documentation

**Test Coverage**:
- Expression evaluation correctness
- Conditional transitions in workflows
- DAG + Parallel + Context + Conditions together
- Branch coverage (both paths tested)

**Documentation**:
- How to define conditional workflows
- Expression syntax reference
- Examples (approval workflows, error handling, etc.)

---

## Code Quality Standards (All Phases)

### 1. Testing Requirements
- ✅ Unit tests for all new classes/methods (>80% coverage)
- ✅ Integration tests for cross-component features
- ✅ Backward compatibility tests (Phase 1 still passes)
- ✅ Edge case tests (null values, size limits, concurrency)

### 2. Code Structure
- ✅ Clean architecture (business logic / persistence / API)
- ✅ Package organization (model / repository / service / controller)
- ✅ Naming conventions (Java standard camelCase, descriptive names)
- ✅ Documentation (Javadoc for public APIs, inline comments for complex logic)

### 3. Documentation
- ✅ JavaDoc on all public methods
- ✅ Update Features.md with status
- ✅ Update decisions.md with rationale
- ✅ Example code in README or guides
- ✅ Architecture diagrams where helpful

### 4. Verification Checklist
For each phase:
- [ ] All new tests pass (100%)
- [ ] Phase 1 tests still pass (backward compatibility)
- [ ] No compilation warnings
- [ ] Code formatted consistently
- [ ] Documentation updated
- [ ] Commit with clear message

---

## Recommended Order (This Session)

**Today (Session 1)**:
1. ✅ Phase 2 Day 1 COMPLETE (Domain + Repository + 19 tests)
2. Phase 2 Day 2: Engine Integration (This Session - 2-3 hours)
3. Phase 2 Integration Tests (1 hour)

**Next Session (Session 2)**:
1. Phase 2 Documentation (30 mins)
2. Phase 3 Day 1: Expression Engine (1-2 hours)
3. Phase 3 Days 2-3: Workflow Model Updates (2-3 hours)

**Following Sessions**:
1. Phase 3 Integration Tests
2. Phase 3 Documentation
3. Phase 4 planning (Event-Driven Triggers)

---

## Success Criteria

### Phase 2 Success:
✅ All 19 Phase 2 tests passing  
✅ All 15 Phase 1 tests still passing (no regression)  
✅ Phase 1 + Phase 2 integration tests (15+ new tests)  
✅ ExecutionContext fully integrated into engine  
✅ Documentation updated  

**Total: 49+ tests passing, zero failures**

### Phase 3 Success:
✅ Expression evaluator working correctly  
✅ Conditional branching in workflows  
✅ All DAG + Parallel + Context + Branching scenarios tested  
✅ 30+ total Phase 3 tests passing  
✅ Documentation complete  

**Total: 79+ tests passing, zero failures**

---

## Risk Mitigation

| Risk | Likelihood | Mitigation |
|------|-----------|-----------|
| Phase 1 regression | Low | Run Phase 1 tests continuously during Phase 2 |
| ExecutionContext integration issues | Low | Unit tests before engine integration |
| Expression parsing bugs | Medium | Comprehensive unit tests for DSL parser |
| Concurrent access issues | Low | Leverage optimistic locking from Phase 2 |

---

## Estimated Timeline

- **Phase 2 Completion**: End of current session (~3-4 hours remaining)
- **Phase 3 Completion**: Next 2-3 hours of focused work
- **Total to reach V3.3 complete**: ~6-7 hours from now

After this, you'll have:
- ✅ DAG Workflows
- ✅ Parallel Execution
- ✅ Execution Context
- ✅ Conditional Branching

That's a **production-grade orchestration engine** at V3.3 level.

