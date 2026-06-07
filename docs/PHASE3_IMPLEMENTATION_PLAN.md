# Phase 3 Implementation Plan: Conditional Branching & Expression Engine (V3.5)

**Status:** 📋 Planning Phase  
**Depends On:** Phase 2 ExecutionContext ✅ (READY)  
**Timeline:** 2-3 days  
**Estimated LOC:** 1500-2000 lines  

---

## Overview

Phase 3 adds dynamic path selection capability to workflows. Transitions between steps will be based on workflow state and step outputs stored in ExecutionContext, enabling conditional branching patterns.

**Example Use Case:**
```java
// Step1: Fetch user order
FetchOrder → stores { orderId, amount, status }

// Step2: Decision point  
if (amount > 1000) 
  → ManualApproval
else 
  → AutoProcess
```

---

## Phase 2 Foundation Ready ✅

**What Phase 2 Provided:**
- ✅ ExecutionContext: Stores workflow state + step outputs
- ✅ Context persistence: JDBC H2/MySQL repository
- ✅ Step output recording: Automatic capture in context
- ✅ Engine integration: Context loaded/saved per step

**What Phase 3 Will Add:**
- Expression evaluation engine (DSL)
- Conditional transition logic
- Dynamic path resolution
- Context variable substitution

---

## Architecture Design

### 1. Expression Language (DSL)

**Design Pattern:** Simple, typeless expression evaluator

**Syntax:**
```
# Field access
context.orderAmount
context.user.email
stepOutput.status

# Comparisons
context.orderAmount >= 1000
context.status == "PENDING"
stepOutput.amount > 500

# Logical operators
context.orderAmount > 1000 && context.approved == true
context.status == "NEW" || context.status == "DRAFT"

# NOT operator
!context.approved
```

**Implementation Approach:**
- Recursive descent parser (hand-written, ~300 lines)
- No external expression library (keep lightweight)
- Support: Variables, field access, literals, operators
- Type coercion: All values as Object/String during evaluation

### 2. TransitionResolver Enhancement

**Current State:**
- Resolves next steps based on DAG dependencies
- Deterministic: Same input → Same output

**Enhancement for Phase 3:**
- Add conditional transitions to WorkflowStep
- Each transition has: targetSteps + condition (optional)
- If condition evaluates true → add to executable steps
- If no condition → always executable (backward compatible)

### 3. New Components

```
├── expression/
│   ├── ExpressionParser.java          (DSL parsing)
│   ├── ExpressionEvaluator.java       (Evaluation engine)
│   ├── ExpressionContext.java         (Variable bindings)
│   ├── Token.java                     (Lexer tokens)
│   └── exception/
│       ├── ExpressionParseException
│       └── ExpressionEvaluationException
│
├── transition/
│   └── ConditionalTransition.java     (Condition + targets)
│
└── Test files
    ├── ExpressionParserTest           (19 tests)
    ├── ExpressionEvaluatorTest        (25 tests)
    ├── ConditionalBranchingTest       (10 tests)
    └── Phase3IntegrationTest          (8 tests)
```

---

## Implementation Roadmap

### Day 1: Expression Engine Core

**Task 1.1: Lexer & Token Stream** (2 hours)
- Tokenize expression strings
- Support: identifiers, literals, operators, parentheses
- File: `expression/Token.java`, `Lexer.java`
- Tests: `ExpressionParserTest` (5 tests for lexer)

**Task 1.2: Recursive Descent Parser** (2 hours)
- Build AST from token stream
- Grammar:
  ```
  expression → comparison ((AND | OR) comparison)*
  comparison → unary ((EQ | NE | LT | LE | GT | GE) unary)*
  unary → NOT unary | primary
  primary → LPAREN expression RPAREN | field_access | literal
  field_access → IDENTIFIER (DOT IDENTIFIER)*
  literal → NUMBER | STRING | BOOLEAN | NULL
  ```
- File: `expression/ExpressionParser.java`
- Tests: `ExpressionParserTest` (12 tests for parser)

**Task 1.3: AST Evaluator** (2 hours)
- Walk AST and evaluate at runtime
- Variable resolution from ExecutionContext
- Type coercion rules
- File: `expression/ExpressionEvaluator.java`
- Tests: `ExpressionEvaluatorTest` (25 tests)

**End of Day 1 Target:** 10/10 Phase 3 core tests passing

### Day 2: Engine Integration & Conditional Branching

**Task 2.1: ConditionalTransition Model** (1 hour)
- Add to `WorkflowStep`
- Structure: List of (condition, targetSteps) pairs
- File: `transition/ConditionalTransition.java`
- Update: `WorkflowStep.java`, `WorkflowDefinition.Builder`

**Task 2.2: TransitionResolver Enhancement** (2 hours)
- Update `TransitionResolver.resolveNextSteps()`
- For each conditional transition:
  1. Evaluate condition against ExecutionContext
  2. If true → add target steps to next executable
  3. If false → skip
- Backward compatible: Non-conditional transitions always execute
- File: `transition/TransitionResolver.java` (enhance)
- Tests: `ConditionalBranchingTest` (10 tests)

**Task 2.3: Engine Context Passing** (1 hour)
- Pass ExecutionContext to TransitionResolver
- Update `DurableWorkflowEngine.selectNextSteps()` call
- Ensure context available at decision points
- File: `runtime/service/DurableWorkflowEngine.java`

**End of Day 2 Target:** 8/8 integration tests passing

### Day 3: Comprehensive Testing & Documentation

**Task 3.1: Phase 3 Integration Tests** (2 hours)
- End-to-end conditional branching workflows
- Test scenarios:
  1. Simple if-then-else
  2. Multiple parallel branches with conditions
  3. Diamond pattern with conditions
  4. Context state changes during execution
  5. Nested condition scenarios
- File: `Phase3ConditionalBranchingIntegrationTest.java`
- Tests: 8 comprehensive scenarios

**Task 3.2: Backward Compatibility Tests** (1 hour)
- Verify Phase 1 & 2 tests still pass (100%)
- Ensure DAG workflows work without conditions
- Ensure context-less workflows don't break
- Target: 84/84 tests passing

**Task 3.3: Documentation** (1 hour)
- Update Features.md with Phase 3 description
- Create Phase 3 Architecture ADR
- Document expression DSL syntax
- Add usage examples

**End of Day 3 Target:** 
- ✅ 35 Phase 3 tests passing (100%)
- ✅ 84+ Phase 1/2 tests still passing (backward compat)
- ✅ Documentation complete

---

## Test Strategy

### Phase 3 Test Suite: 62 Tests Total

**Expression Engine Tests (44 tests):**
- Lexer/Parser: 17 tests
  - Valid expressions: 8 tests
  - Invalid expressions: 5 tests
  - Edge cases: 4 tests
- Evaluator: 25 tests
  - Field access: 5 tests
  - Operators: 10 tests
  - Type coercion: 5 tests
  - Null handling: 5 tests
  
**Integration Tests (18 tests):**
- Conditional branching: 10 tests
  - Simple if-then-else: 2 tests
  - Multiple conditions: 2 tests
  - Nested conditions: 2 tests
  - State mutations: 2 tests
  - Error scenarios: 2 tests
- End-to-end workflows: 8 tests
  - DAG + conditions: 3 tests
  - Parallel + conditions: 2 tests
  - Retry + conditions: 2 tests
  - Idempotency + conditions: 1 test

**Backward Compatibility:**
- All Phase 1/2 tests should still pass (84+ tests)
- Non-conditional workflows unchanged
- Context-less workflows still work

### Test File Locations
```
workflow-engine/src/test/java/core/expression/
  ├── ExpressionParserTest
  ├── ExpressionLexerTest
  └── ExpressionEvaluatorTest

workflow-runtime/src/test/java/runtime/
  ├── Phase3ConditionalBranchingIntegrationTest
  └── Phase3IndependentTests
```

---

## Expression DSL Examples

### Example 1: Simple Comparison
```java
// Condition: Amount > 1000
condition = "context.amount > 1000"

// In context: { amount: 1500 }
// Result: true
```

### Example 2: Field Access
```java
// Condition: User is approved
condition = "context.user.approved == true"

// In context: { user: { approved: true, name: "John" } }
// Result: true
```

### Example 3: Logical Operators
```java
// Condition: Complex business rule
condition = "context.amount > 1000 && context.risk.level == 'HIGH' || context.vip == true"

// In context: { amount: 2000, risk: { level: 'HIGH' }, vip: false }
// Result: true
```

### Example 4: Workflow Integration
```java
// WorkflowDefinition with conditions
WorkflowDefinition.builder()
  .id("ConditionalApproval")
  .addStep(new WorkflowStep("FetchOrder", "FetchStepType"))
  .addStep(new WorkflowStep("ManualApproval", "ApprovalStepType",
    ConditionalTransition.builder()
      .condition("context.orderAmount > 1000")
      .dependsOn("FetchOrder")
      .build()))
  .addStep(new WorkflowStep("AutoProcess", "ProcessStepType",
    ConditionalTransition.builder()
      .condition("context.orderAmount <= 1000")
      .dependsOn("FetchOrder")
      .build()))
  .build();
```

---

## API Design

### Expression Evaluation
```java
// Parse expression
ExpressionParser parser = new ExpressionParser();
Expression expr = parser.parse("context.amount > 1000");

// Create evaluation context
ExpressionContext context = new ExpressionContext();
context.set("context.amount", 1500);
context.set("context.user.name", "John");

// Evaluate
ExpressionEvaluator evaluator = new ExpressionEvaluator();
Object result = evaluator.evaluate(expr, context);
// result = true
```

### Conditional Transitions
```java
// Create conditional transition
ConditionalTransition transition = ConditionalTransition.builder()
  .condition("context.amount > 1000")
  .addTargetStep("ManualApproval")
  .build();

// Attach to step
WorkflowStep step = new WorkflowStep("CheckAmount", "DecisionStep");
step.addConditionalTransition(transition);

// Engine evaluates condition during execution
```

---

## Success Criteria

✅ **Feature Complete:**
- Expression parser handles all syntax
- Evaluator correctly resolves context variables
- Conditional transitions work in DAG workflows
- All 62 Phase 3 tests passing

✅ **Backward Compatible:**
- Phase 1 tests: 100% passing
- Phase 2 tests: 100% passing
- Non-conditional workflows unaffected
- Context-less workflows still work

✅ **Code Quality:**
- No compilation errors
- Comprehensive JavaDoc
- No unused imports
- Consistent style

✅ **Performance:**
- Expression parsing < 1ms
- Evaluation < 0.5ms
- No memory leaks
- Thread-safe

✅ **Documentation:**
- API documentation
- Usage examples
- Architecture ADR
- Migration guide (if needed)

---

## Risks & Mitigations

| Risk | Impact | Mitigation |
|------|--------|-----------|
| Expression DSL too complex | User confusion, bugs | Start simple, iteratively expand |
| Performance degradation | Latency increase | Benchmark expression evaluation |
| Context missing at eval time | Runtime NPE | Defensive null-checks, safe defaults |
| Breaking Phase 1/2 | Regression | Comprehensive backward compat tests |
| Infinite recursion in AST | Stack overflow | Depth limits in parser |

---

## Phase 3 Dependencies

- ✅ Phase 1: DAG Workflows (COMPLETE)
- ✅ Phase 2: ExecutionContext (COMPLETE)
- ❌ Phase 3: Conditional Branching (PENDING - THIS PHASE)
- 📋 Phase 4: Event-Driven Triggers (after Phase 3)
- 📋 Phase 5: Cron Scheduling (after Phase 4)

---

## Next Steps

1. **Immediate:** Review this plan with team
2. **Day 1:** Implement Expression Engine
3. **Day 2:** Engine Integration & Conditional Logic
4. **Day 3:** Testing & Documentation
5. **Then:** Phase 4 (Event-Driven Triggers)

---

## Questions to Resolve

1. **Type System:** Should expressions support type checking or coerce everything to Object/String?
   - **Recommendation:** Coerce everything for simplicity
   
2. **Functions:** Should expressions support functions like `length()`, `substring()`, etc.?
   - **Recommendation:** No functions in V3, add in Phase 5 if needed
   
3. **Nested Conditions:** Should we support nested conditions `(a AND b) OR (c AND d)`?
   - **Recommendation:** Yes, via recursive descent parser
   
4. **Performance:** Cache parsed expressions or parse on each evaluation?
   - **Recommendation:** Cache in TransitionResolver for repeated conditions

---

## Approval & Sign-Off

**Planned By:** AI Assistant (GitHub Copilot)  
**Estimated Start:** Upon Phase 2 Completion  
**Estimated Duration:** 3 days  
**Expected Outcome:** 62 Phase 3 tests passing + 84+ backward compat tests  

**Ready to proceed?** ✅ YES - Phase 2 foundation is solid and Phase 3 depends only on Phase 2.
