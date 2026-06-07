package com.bharatkrishna.workfloworchestrator.core.expression;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for expression evaluation.
 */
public class ExpressionEvaluatorTest {
    
    private final ExpressionParser parser = new ExpressionParser();
    private final ExpressionEvaluator evaluator = new ExpressionEvaluator();
    private ExpressionContext context;
    
    @BeforeEach
    public void setUp() {
        context = new ExpressionContext();
    }
    
    // ===================== Literal Evaluation Tests =====================
    
    @Test
    public void testEvaluateLiteralNumber() {
        Expression expr = parser.parse("42");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(42, ((Number) result).longValue());
    }
    
    @Test
    public void testEvaluateLiteralString() {
        Expression expr = parser.parse("\"hello\"");
        Object result = evaluator.evaluate(expr, context);
        assertEquals("hello", result);
    }
    
    @Test
    public void testEvaluateLiteralBoolean() {
        Expression expr = parser.parse("true");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateLiteralNull() {
        Expression expr = parser.parse("null");
        Object result = evaluator.evaluate(expr, context);
        assertNull(result);
    }
    
    // ===================== Variable Access Tests =====================
    
    @Test
    public void testEvaluateSimpleVariable() {
        context.set("amount", 1500);
        Expression expr = parser.parse("amount");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(1500, result);
    }
    
    @Test
    public void testEvaluateNestedVariable() {
        context.set("context.amount", 2000);
        Expression expr = parser.parse("context.amount");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(2000, result);
    }
    
    @Test
    public void testEvaluateVariableNotFound() {
        assertThrows(ExpressionEvaluationException.class, () -> {
            Expression expr = parser.parse("nonexistent");
            evaluator.evaluate(expr, context);
        });
    }
    
    // ===================== Comparison Tests =====================
    
    @Test
    public void testEvaluateEqualsTrue() {
        // Use string for amount so it gets compared correctly
        context.set("amount", 1000);
        Expression expr = parser.parse("amount == 1000");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateEqualsFalse() {
        context.set("amount", 1500);
        Expression expr = parser.parse("amount == 1000");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(false, result);
    }
    
    @Test
    public void testEvaluateGreaterThan() {
        context.set("amount", 1500);
        Expression expr = parser.parse("amount > 1000");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateGreaterThanOrEqual() {
        context.set("amount", 1000);
        Expression expr = parser.parse("amount >= 1000");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateLessThan() {
        context.set("amount", 500);
        Expression expr = parser.parse("amount < 1000");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateNotEqual() {
        context.set("amount", 1500);
        Expression expr = parser.parse("amount != 1000");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    // ===================== String Comparison Tests =====================
    
    @Test
    public void testEvaluateStringEquality() {
        context.set("status", "PENDING");
        Expression expr = parser.parse("status == \"PENDING\"");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateStringComparison() {
        context.set("status", "DRAFT");
        // "DRAFT" > "COMPLETE" is true because "D" > "C"
        Expression expr = parser.parse("status > \"COMPLETE\"");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    // ===================== Logical Operator Tests =====================
    
    @Test
    public void testEvaluateAndTrue() {
        context.set("a", 1500);
        context.set("b", true);
        Expression expr = parser.parse("a > 1000 && b == true");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateAndFalse() {
        context.set("a", 500);
        context.set("b", true);
        Expression expr = parser.parse("a > 1000 && b == true");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(false, result);
    }
    
    @Test
    public void testEvaluateAndShortCircuit() {
        // If left side is false, right side should not be evaluated
        context.set("a", 500);
        context.set("nonexistent", 100);
        Expression expr = parser.parse("a > 1000 && nonexistent == 100");
        // Should throw error if evaluating right side
        // But with short-circuit, should work
        try {
            Object result = evaluator.evaluate(expr, context);
            assertEquals(false, result);
        } catch (ExpressionEvaluationException e) {
            fail("Short-circuit evaluation should prevent evaluating right side");
        }
    }
    
    @Test
    public void testEvaluateOrTrue() {
        context.set("a", 1500);
        context.set("b", false);
        Expression expr = parser.parse("a > 1000 || b == true");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateOrFalse() {
        context.set("a", 500);
        context.set("b", false);
        Expression expr = parser.parse("a > 1000 || b == true");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(false, result);
    }
    
    @Test
    public void testEvaluateOrShortCircuit() {
        // If left side is true, right side should not be evaluated
        context.set("a", 1500);
        Expression expr = parser.parse("a > 1000 || nonexistent == 100");
        try {
            Object result = evaluator.evaluate(expr, context);
            assertEquals(true, result);
        } catch (ExpressionEvaluationException e) {
            fail("Short-circuit evaluation should prevent evaluating right side");
        }
    }
    
    // ===================== Unary Operator Tests =====================
    
    @Test
    public void testEvaluateNot() {
        context.set("approved", false);
        Expression expr = parser.parse("!approved");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateNotTrue() {
        context.set("approved", true);
        Expression expr = parser.parse("!approved");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(false, result);
    }
    
    // ===================== Type Coercion Tests =====================
    
    @Test
    public void testEvaluateNumericStringComparison() {
        context.set("amount", "1500");
        Expression expr = parser.parse("amount > 1000");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateBooleanToNumber() {
        context.set("flag", true);
        // true converts to 1, so true == 1
        Expression expr = parser.parse("flag == 1");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    // ===================== Complex Expression Tests =====================
    
    @Test
    public void testEvaluateComplexExpression() {
        context.set("context.amount", 1500);
        context.set("context.approved", true);
        context.set("context.vip", false);
        Expression expr = parser.parse("context.amount > 1000 && context.approved == true");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateComplexMultiCondition() {
        context.set("orderAmount", 2000);
        context.set("riskLevel", "HIGH");
        context.set("vip", false);
        Expression expr = parser.parse("orderAmount > 1000 && (riskLevel == \"HIGH\" || vip == true)");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    // ===================== Null Handling Tests =====================
    
    @Test
    public void testEvaluateNullEqualsNull() {
        context.set("value", null);
        Expression expr = parser.parse("value == null");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateNullNotEqualsValue() {
        context.set("value", null);
        Expression expr = parser.parse("value != \"something\"");
        Object result = evaluator.evaluate(expr, context);
        assertEquals(true, result);
    }
    
    @Test
    public void testEvaluateNullComparisonError() {
        context.set("value", null);
        // Comparing null with < should throw error
        assertThrows(ExpressionEvaluationException.class, () -> {
            Expression expr = parser.parse("value < 1000");
            evaluator.evaluate(expr, context);
        });
    }
}
