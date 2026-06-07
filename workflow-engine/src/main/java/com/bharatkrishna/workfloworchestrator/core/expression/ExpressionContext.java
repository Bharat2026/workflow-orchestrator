package com.bharatkrishna.workfloworchestrator.core.expression;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Context for expression evaluation.
 * 
 * Holds variable bindings used during expression evaluation.
 * Variables can be accessed using dot notation:
 *   - "context.amount"
 *   - "context.user.email"
 *   - "stepOutput.status"
 */
public class ExpressionContext {
    
    private final Map<String, Object> variables = new HashMap<>();
    
    /**
     * Sets a variable value.
     * 
     * @param name Variable name (can use dot notation for nested access)
     * @param value Variable value
     */
    public void set(String name, Object value) {
        Objects.requireNonNull(name, "Variable name cannot be null");
        variables.put(name, value);
    }
    
    /**
     * Gets a variable value.
     * 
     * @param name Variable name (can use dot notation for nested access)
     * @return Variable value, or null if not found
     */
    public Object get(String name) {
        Objects.requireNonNull(name, "Variable name cannot be null");
        
        // Direct lookup first
        if (variables.containsKey(name)) {
            return variables.get(name);
        }
        
        // Support nested field access (e.g., "user.email")
        Object value = getNestedValue(name);
        if (value != null || variables.containsKey(name)) {
            return value;
        }
        
        // Not found
        return null;
    }
    
    /**
     * Gets a nested field value using dot notation.
     * For example, "context.amount" looks up "context" then accesses "amount" field.
     * 
     * @param path Dot notation path
     * @return Value at path, or null if not found
     */
    private Object getNestedValue(String path) {
        String[] parts = path.split("\\.");
        
        if (parts.length == 1) {
            return variables.get(path);
        }
        
        // Recursively resolve nested path
        Object current = variables.get(parts[0]);
        
        for (int i = 1; i < parts.length; i++) {
            if (current == null) {
                return null;
            }
            
            // Try to access field using reflection or map access
            current = getFieldValue(current, parts[i]);
        }
        
        return current;
    }
    
    /**
     * Gets a field value from an object using reflection or map access.
     * 
     * @param object Object to access
     * @param fieldName Field name
     * @return Field value, or null if not found
     */
    private Object getFieldValue(Object object, String fieldName) {
        if (object == null) {
            return null;
        }
        
        // If it's a map, use map access
        if (object instanceof Map) {
            return ((Map<?, ?>) object).get(fieldName);
        }
        
        // Try reflection to access field
        try {
            // Look for getter method first
            String getterName = "get" + capitalizeFirst(fieldName);
            java.lang.reflect.Method getter = object.getClass().getMethod(getterName);
            getter.setAccessible(true);
            return getter.invoke(object);
        } catch (Exception e1) {
            // Try direct field access
            try {
                java.lang.reflect.Field field = object.getClass().getDeclaredField(fieldName);
                field.setAccessible(true);
                return field.get(object);
            } catch (Exception e2) {
                // Field not found
                return null;
            }
        }
    }
    
    /**
     * Checks if a variable exists in the context.
     * 
     * @param name Variable name
     * @return true if variable exists
     */
    public boolean has(String name) {
        if (variables.containsKey(name)) {
            return true;
        }
        
        // Check nested path
        String[] parts = name.split("\\.");
        if (parts.length == 1) {
            return false;
        }
        
        // Check if root exists
        if (!variables.containsKey(parts[0])) {
            return false;
        }
        
        // Try to navigate nested path
        Object current = variables.get(parts[0]);
        for (int i = 1; i < parts.length; i++) {
            if (current == null) {
                return false;
            }
            current = getFieldValue(current, parts[i]);
            if (current == null && i < parts.length - 1) {
                return false;
            }
        }
        
        return true;
    }
    
    /**
     * Clears all variables from the context.
     */
    public void clear() {
        variables.clear();
    }
    
    /**
     * Returns a copy of all variables.
     * 
     * @return Map of variables
     */
    public Map<String, Object> getVariables() {
        return new HashMap<>(variables);
    }
    
    private String capitalizeFirst(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        return str.substring(0, 1).toUpperCase() + str.substring(1);
    }
    
    @Override
    public String toString() {
        return "ExpressionContext{" +
                "variables=" + variables +
                '}';
    }
}
