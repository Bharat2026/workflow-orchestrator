package com.bharatkrishna.workfloworchestrator.infrastructure.routing;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for FilterExpressionEvaluator
 */
public class FilterExpressionEvaluatorTest {

    @Test
    public void testEqualityCheck() {
        Map<String, Object> data = new HashMap<>();
        data.put("status", "active");
        
        assertTrue(FilterExpressionEvaluator.evaluate("status == 'active'", data));
        assertFalse(FilterExpressionEvaluator.evaluate("status == 'inactive'", data));
    }

    @Test
    public void testGreaterThanNumeric() {
        Map<String, Object> data = new HashMap<>();
        data.put("amount", 150.0);
        
        assertTrue(FilterExpressionEvaluator.evaluate("amount > 100", data));
        assertFalse(FilterExpressionEvaluator.evaluate("amount > 200", data));
    }

    @Test
    public void testLessThanNumeric() {
        Map<String, Object> data = new HashMap<>();
        data.put("count", 5);
        
        assertTrue(FilterExpressionEvaluator.evaluate("count < 10", data));
        assertFalse(FilterExpressionEvaluator.evaluate("count < 3", data));
    }

    @Test
    public void testContainsString() {
        Map<String, Object> data = new HashMap<>();
        data.put("email", "user@example.com");
        
        assertTrue(FilterExpressionEvaluator.evaluate("email contains 'example'", data));
        assertFalse(FilterExpressionEvaluator.evaluate("email contains 'other'", data));
    }

    @Test
    public void testNoFilter() {
        assertTrue(FilterExpressionEvaluator.evaluate("", new HashMap<>()));
        assertTrue(FilterExpressionEvaluator.evaluate(null, new HashMap<>()));
    }

    @Test
    public void testMissingField() {
        Map<String, Object> data = new HashMap<>();
        data.put("name", "John");
        
        assertFalse(FilterExpressionEvaluator.evaluate("missing == 'value'", data));
    }

    @Test
    public void testInvalidExpression() {
        Map<String, Object> data = new HashMap<>();
        data.put("status", "active");
        
        // Invalid expressions return false
        assertFalse(FilterExpressionEvaluator.evaluate("invalid syntax", data));
    }

    @Test
    public void testIntegerValues() {
        Map<String, Object> data = new HashMap<>();
        data.put("userId", 42);
        
        assertTrue(FilterExpressionEvaluator.evaluate("userId > 40", data));
        assertTrue(FilterExpressionEvaluator.evaluate("userId == '42'", data));
    }

    @Test
    public void testWhitespaceHandling() {
        Map<String, Object> data = new HashMap<>();
        data.put("status", "pending");
        
        assertTrue(FilterExpressionEvaluator.evaluate("  status  ==  'pending'  ", data));
    }
}
