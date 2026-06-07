package com.bharatkrishna.workfloworchestrator.infrastructure.routing;

import java.util.Map;

/**
 * Filter expression evaluator for EventTrigger matching
 * Supports expressions like: "status == 'active'" or "amount > 100"
 */
public class FilterExpressionEvaluator {

    /**
     * Evaluates a filter expression against event data
     * 
     * @param expression Filter expression (e.g., "status == 'active'")
     * @param eventData Event payload to evaluate against
     * @return true if event matches the filter, false otherwise
     */
    public static boolean evaluate(String expression, Map<String, Object> eventData) {
        if (expression == null || expression.isEmpty()) {
            // No filter = matches all events
            return true;
        }
        
        try {
            return evaluateExpression(expression, eventData);
        } catch (Exception e) {
            // Invalid expression format
            return false;
        }
    }

    /**
     * Internal evaluation logic supporting basic comparisons
     */
    private static boolean evaluateExpression(String expression, Map<String, Object> eventData) {
        // Support equality check: field == 'value'
        if (expression.contains("==")) {
            return evaluateEquality(expression, eventData);
        }
        
        // Support greater than: field > value
        if (expression.contains(">")) {
            return evaluateGreaterThan(expression, eventData);
        }
        
        // Support less than: field < value
        if (expression.contains("<")) {
            return evaluateLessThan(expression, eventData);
        }
        
        // Support contains: field contains 'value'
        if (expression.contains("contains")) {
            return evaluateContains(expression, eventData);
        }
        
        return false;
    }

    private static boolean evaluateEquality(String expression, Map<String, Object> eventData) {
        String[] parts = expression.split("==");
        if (parts.length != 2) return false;
        
        String fieldName = parts[0].trim();
        String expectedValue = parts[1].trim().replaceAll("['\"]", "");
        
        Object actualValue = eventData.get(fieldName);
        return actualValue != null && actualValue.toString().equals(expectedValue);
    }

    private static boolean evaluateGreaterThan(String expression, Map<String, Object> eventData) {
        String[] parts = expression.split(">");
        if (parts.length != 2) return false;
        
        String fieldName = parts[0].trim();
        String expectedValue = parts[1].trim();
        
        Object actualValue = eventData.get(fieldName);
        if (actualValue == null) return false;
        
        try {
            double actual = Double.parseDouble(actualValue.toString());
            double expected = Double.parseDouble(expectedValue);
            return actual > expected;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean evaluateLessThan(String expression, Map<String, Object> eventData) {
        String[] parts = expression.split("<");
        if (parts.length != 2) return false;
        
        String fieldName = parts[0].trim();
        String expectedValue = parts[1].trim();
        
        Object actualValue = eventData.get(fieldName);
        if (actualValue == null) return false;
        
        try {
            double actual = Double.parseDouble(actualValue.toString());
            double expected = Double.parseDouble(expectedValue);
            return actual < expected;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean evaluateContains(String expression, Map<String, Object> eventData) {
        String[] parts = expression.split("contains");
        if (parts.length != 2) return false;
        
        String fieldName = parts[0].trim();
        String expectedValue = parts[1].trim().replaceAll("['\"]", "");
        
        Object actualValue = eventData.get(fieldName);
        return actualValue != null && actualValue.toString().contains(expectedValue);
    }
}
