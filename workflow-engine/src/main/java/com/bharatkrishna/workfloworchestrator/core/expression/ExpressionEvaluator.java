package com.bharatkrishna.workfloworchestrator.core.expression;

import java.util.Map;
import java.util.Objects;

/**
 * Evaluates expressions against a context.
 * 
 * Walks the AST and evaluates each node:
 * - Literals: Returns the literal value
 * - Variables: Looks up in context (supports nested field access via dot notation)
 * - Binary operations: Applies operator to left and right results
 * - Unary operations: Applies operator to operand result
 */
public class ExpressionEvaluator {
    
    /**
     * Evaluates an expression against a context.
     * 
     * @param expression Parsed expression (AST)
     * @param context Context with variable bindings (e.g., "context.amount" → 1500)
     * @return Result of evaluation (typically Boolean for conditional branching)
     * @throws ExpressionEvaluationException if evaluation fails
     */
    public Object evaluate(Expression expression, ExpressionContext context) {
        Objects.requireNonNull(expression, "Expression cannot be null");
        Objects.requireNonNull(context, "Context cannot be null");
        
        try {
            return evaluateExpression(expression, context);
        } catch (ExpressionEvaluationException e) {
            throw e;
        } catch (Exception e) {
            throw new ExpressionEvaluationException("Failed to evaluate expression: " + e.getMessage(), e);
        }
    }
    
    private Object evaluateExpression(Expression expr, ExpressionContext context) {
        if (expr instanceof Expression.Literal) {
            return ((Expression.Literal) expr).getValue();
        }
        
        if (expr instanceof Expression.VariableAccess) {
            return evaluateVariable((Expression.VariableAccess) expr, context);
        }
        
        if (expr instanceof Expression.BinaryOp) {
            return evaluateBinaryOp((Expression.BinaryOp) expr, context);
        }
        
        if (expr instanceof Expression.UnaryOp) {
            return evaluateUnaryOp((Expression.UnaryOp) expr, context);
        }
        
        throw new ExpressionEvaluationException("Unknown expression type: " + expr.getClass().getName());
    }
    
    private Object evaluateVariable(Expression.VariableAccess var, ExpressionContext context) {
        String varName = var.getVariableName();
        
        // Check if variable exists (even if value is null)
        if (!context.has(varName)) {
            throw new ExpressionEvaluationException("Variable not found: " + varName);
        }
        
        Object value = context.get(varName);
        return value;  // May be null, but that's OK
    }
    
    private Object evaluateBinaryOp(Expression.BinaryOp binOp, ExpressionContext context) {
        Object left = evaluateExpression(binOp.getLeft(), context);
        
        // Short-circuit evaluation for logical operators
        if (binOp.getOperator() == Token.Type.AND) {
            Object leftBool = toBoolean(left);
            if (!((Boolean) leftBool)) {
                return false; // Short-circuit: left is false, don't evaluate right
            }
            Object right = evaluateExpression(binOp.getRight(), context);
            return toBoolean(right);
        }
        
        if (binOp.getOperator() == Token.Type.OR) {
            Object leftBool = toBoolean(left);
            if ((Boolean) leftBool) {
                return true; // Short-circuit: left is true, don't evaluate right
            }
            Object right = evaluateExpression(binOp.getRight(), context);
            return toBoolean(right);
        }
        
        // For comparison operators, need both sides
        Object right = evaluateExpression(binOp.getRight(), context);
        
        return applyBinaryOperator(left, binOp.getOperator(), right);
    }
    
    private Object evaluateUnaryOp(Expression.UnaryOp unaryOp, ExpressionContext context) {
        Object operand = evaluateExpression(unaryOp.getOperand(), context);
        
        if (unaryOp.getOperator() == Token.Type.NOT) {
            return !toBoolean(operand);
        }
        
        throw new ExpressionEvaluationException("Unknown unary operator: " + unaryOp.getOperator());
    }
    
    private Object applyBinaryOperator(Object left, Token.Type operator, Object right) {
        // Handle null comparisons
        if (left == null || right == null) {
            return applyNullSafeComparison(left, operator, right);
        }
        
        // Comparison operators
        switch (operator) {
            case EQ:
                // Use numeric comparison if both are numbers
                if ((left instanceof Number) && (right instanceof Number)) {
                    return ((Number) left).doubleValue() == ((Number) right).doubleValue();
                }
                // Handle Boolean vs Number comparison
                if ((left instanceof Boolean || right instanceof Boolean) &&
                    (left instanceof Number || right instanceof Number)) {
                    try {
                        return toNumber(left) == toNumber(right);
                    } catch (Exception e) {
                        return left.equals(right);
                    }
                }
                // Otherwise use equals
                return left.equals(right);
            case NE:
                // Use numeric comparison if both are numbers
                if ((left instanceof Number) && (right instanceof Number)) {
                    return ((Number) left).doubleValue() != ((Number) right).doubleValue();
                }
                // Handle Boolean vs Number comparison
                if ((left instanceof Boolean || right instanceof Boolean) &&
                    (left instanceof Number || right instanceof Number)) {
                    try {
                        return toNumber(left) != toNumber(right);
                    } catch (Exception e) {
                        return !left.equals(right);
                    }
                }
                // Otherwise use equals
                return !left.equals(right);
            case LT:
                return compare(left, right) < 0;
            case LE:
                return compare(left, right) <= 0;
            case GT:
                return compare(left, right) > 0;
            case GE:
                return compare(left, right) >= 0;
            default:
                throw new ExpressionEvaluationException("Unknown binary operator: " + operator);
        }
    }
    
    private Object applyNullSafeComparison(Object left, Token.Type operator, Object right) {
        // Null handling for comparisons
        switch (operator) {
            case EQ:
                return left == null && right == null || (left != null && left.equals(right));
            case NE:
                return !(left == null && right == null) && (left == null || !left.equals(right));
            case LT:
            case LE:
            case GT:
            case GE:
                if (left == null || right == null) {
                    throw new ExpressionEvaluationException(
                        "Cannot compare null value with " + operator + " operator");
                }
                return applyBinaryOperator(left, operator, right);
            default:
                throw new ExpressionEvaluationException("Unknown operator: " + operator);
        }
    }
    
    @SuppressWarnings("unchecked")
    private int compare(Object left, Object right) {
        if (left instanceof Number && right instanceof Number) {
            double leftVal = ((Number) left).doubleValue();
            double rightVal = ((Number) right).doubleValue();
            return Double.compare(leftVal, rightVal);
        }
        
        // Try to coerce both to numbers if one is a number and one is a string
        if ((left instanceof Number && right instanceof String) ||
            (left instanceof String && right instanceof Number)) {
            try {
                double leftVal = toNumber(left);
                double rightVal = toNumber(right);
                return Double.compare(leftVal, rightVal);
            } catch (Exception e) {
                throw new ExpressionEvaluationException(
                    "Cannot compare " + left.getClass().getSimpleName() + 
                    " with " + right.getClass().getSimpleName());
            }
        }
        
        if (left instanceof String && right instanceof String) {
            return ((String) left).compareTo((String) right);
        }
        
        if (left instanceof Comparable && right instanceof Comparable) {
            try {
                return ((Comparable) left).compareTo(right);
            } catch (ClassCastException e) {
                throw new ExpressionEvaluationException(
                    "Cannot compare " + left.getClass().getSimpleName() + 
                    " with " + right.getClass().getSimpleName());
            }
        }
        
        throw new ExpressionEvaluationException(
            "Cannot compare " + left.getClass().getSimpleName() + 
            " with " + right.getClass().getSimpleName());
    }
    
    private double toNumber(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException e) {
                throw new ExpressionEvaluationException("Cannot convert string to number: " + value);
            }
        }
        if (value instanceof Boolean) {
            return ((Boolean) value) ? 1.0 : 0.0;
        }
        throw new ExpressionEvaluationException("Cannot convert " + value.getClass().getSimpleName() + " to number");
    }
    
    private Boolean toBoolean(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value == null) {
            return false;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0.0;
        }
        if (value instanceof String) {
            String str = (String) value;
            return !str.isEmpty() && !str.equalsIgnoreCase("false");
        }
        // Any other non-null object is truthy
        return true;
    }
}
