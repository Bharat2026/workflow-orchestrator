package com.bharatkrishna.workfloworchestrator.core.expression;

import java.util.Objects;

/**
 * Abstract syntax tree node for expressions.
 * 
 * Represents the structure of a parsed expression.
 * Can be: Literal, Variable, Binary operation, Unary operation.
 */
public abstract class Expression {
    
    /**
     * Literal expression (number, string, boolean, null).
     */
    public static class Literal extends Expression {
        private final Object value;
        
        public Literal(Object value) {
            this.value = value;
        }
        
        public Object getValue() {
            return value;
        }
        
        @Override
        public String toString() {
            return String.format("Literal(%s)", value);
        }
    }
    
    /**
     * Variable/field access expression (e.g., "context.amount", "user.email").
     */
    public static class VariableAccess extends Expression {
        private final String variableName;
        
        public VariableAccess(String variableName) {
            this.variableName = Objects.requireNonNull(variableName, "Variable name cannot be null");
        }
        
        public String getVariableName() {
            return variableName;
        }
        
        @Override
        public String toString() {
            return String.format("Var(%s)", variableName);
        }
    }
    
    /**
     * Binary operation (e.g., "a > b", "x && y").
     */
    public static class BinaryOp extends Expression {
        private final Expression left;
        private final Token.Type operator;
        private final Expression right;
        
        public BinaryOp(Expression left, Token.Type operator, Expression right) {
            this.left = Objects.requireNonNull(left, "Left operand cannot be null");
            this.operator = Objects.requireNonNull(operator, "Operator cannot be null");
            this.right = Objects.requireNonNull(right, "Right operand cannot be null");
        }
        
        public Expression getLeft() {
            return left;
        }
        
        public Token.Type getOperator() {
            return operator;
        }
        
        public Expression getRight() {
            return right;
        }
        
        @Override
        public String toString() {
            return String.format("BinOp(%s %s %s)", left, operator, right);
        }
    }
    
    /**
     * Unary operation (e.g., "!x").
     */
    public static class UnaryOp extends Expression {
        private final Token.Type operator;
        private final Expression operand;
        
        public UnaryOp(Token.Type operator, Expression operand) {
            this.operator = Objects.requireNonNull(operator, "Operator cannot be null");
            this.operand = Objects.requireNonNull(operand, "Operand cannot be null");
        }
        
        public Token.Type getOperator() {
            return operator;
        }
        
        public Expression getOperand() {
            return operand;
        }
        
        @Override
        public String toString() {
            return String.format("UnaryOp(%s %s)", operator, operand);
        }
    }
}
