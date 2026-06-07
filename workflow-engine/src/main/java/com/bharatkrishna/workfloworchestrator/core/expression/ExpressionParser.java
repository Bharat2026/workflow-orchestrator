package com.bharatkrishna.workfloworchestrator.core.expression;

import java.util.List;

/**
 * Recursive descent parser for the expression language.
 * 
 * Grammar:
 *   expression → comparison ((AND | OR) comparison)*
 *   comparison → unary ((EQ | NE | LT | LE | GT | GE) unary)*
 *   unary → NOT unary | primary
 *   primary → LPAREN expression RPAREN | field_access | literal
 *   field_access → IDENTIFIER (DOT IDENTIFIER)*
 *   literal → NUMBER | STRING | BOOLEAN | NULL
 */
public class ExpressionParser {
    
    private List<Token> tokens;
    private int current = 0;
    
    /**
     * Parses an expression string.
     * 
     * @param input Expression string to parse
     * @return Parsed expression (AST)
     * @throws ExpressionParseException if parsing fails
     */
    public Expression parse(String input) {
        Lexer lexer = new Lexer(input);
        this.tokens = lexer.tokenize();
        this.current = 0;
        
        Expression expr = parseExpression();
        
        if (!isAtEnd()) {
            throw new ExpressionParseException("Unexpected token after expression: " + peek());
        }
        
        return expr;
    }
    
    /**
     * expression → comparison ((AND | OR) comparison)*
     */
    private Expression parseExpression() {
        Expression expr = parseComparison();
        
        while (match(Token.Type.AND, Token.Type.OR)) {
            Token.Type operator = previous().getType();
            Expression right = parseComparison();
            expr = new Expression.BinaryOp(expr, operator, right);
        }
        
        return expr;
    }
    
    /**
     * comparison → unary ((EQ | NE | LT | LE | GT | GE) unary)*
     */
    private Expression parseComparison() {
        Expression expr = parseUnary();
        
        while (match(Token.Type.EQ, Token.Type.NE, Token.Type.LT, 
                     Token.Type.LE, Token.Type.GT, Token.Type.GE)) {
            Token.Type operator = previous().getType();
            Expression right = parseUnary();
            expr = new Expression.BinaryOp(expr, operator, right);
        }
        
        return expr;
    }
    
    /**
     * unary → NOT unary | primary
     */
    private Expression parseUnary() {
        if (match(Token.Type.NOT)) {
            Expression operand = parseUnary();
            return new Expression.UnaryOp(Token.Type.NOT, operand);
        }
        
        return parsePrimary();
    }
    
    /**
     * primary → LPAREN expression RPAREN | field_access | literal
     */
    private Expression parsePrimary() {
        if (match(Token.Type.LPAREN)) {
            Expression expr = parseExpression();
            if (!match(Token.Type.RPAREN)) {
                throw new ExpressionParseException("Expected ')' after expression at position " + peek().getPosition());
            }
            return expr;
        }
        
        if (check(Token.Type.IDENTIFIER)) {
            return parseFieldAccess();
        }
        
        return parseLiteral();
    }
    
    /**
     * field_access → IDENTIFIER (DOT IDENTIFIER)*
     */
    private Expression parseFieldAccess() {
        StringBuilder field = new StringBuilder();
        
        field.append(consume(Token.Type.IDENTIFIER, "Expected identifier").getValue());
        
        while (match(Token.Type.DOT)) {
            field.append(".");
            field.append(consume(Token.Type.IDENTIFIER, "Expected identifier after '.'").getValue());
        }
        
        return new Expression.VariableAccess(field.toString());
    }
    
    /**
     * literal → NUMBER | STRING | BOOLEAN | NULL
     */
    private Expression parseLiteral() {
        if (match(Token.Type.NUMBER)) {
            return new Expression.Literal(previous().getValue());
        }
        
        if (match(Token.Type.STRING)) {
            return new Expression.Literal(previous().getValue());
        }
        
        if (match(Token.Type.BOOLEAN)) {
            return new Expression.Literal(previous().getValue());
        }
        
        if (match(Token.Type.NULL)) {
            return new Expression.Literal(null);
        }
        
        throw new ExpressionParseException("Unexpected token: " + peek() + " at position " + peek().getPosition());
    }
    
    // Helper methods
    
    private boolean match(Token.Type... types) {
        for (Token.Type type : types) {
            if (check(type)) {
                advance();
                return true;
            }
        }
        return false;
    }
    
    private boolean check(Token.Type type) {
        if (isAtEnd()) {
            return false;
        }
        return peek().getType() == type;
    }
    
    private Token advance() {
        if (!isAtEnd()) {
            current++;
        }
        return previous();
    }
    
    private boolean isAtEnd() {
        return peek().getType() == Token.Type.EOF;
    }
    
    private Token peek() {
        return tokens.get(current);
    }
    
    private Token previous() {
        return tokens.get(current - 1);
    }
    
    private Token consume(Token.Type type, String message) {
        if (check(type)) {
            return advance();
        }
        throw new ExpressionParseException(message + " at position " + peek().getPosition());
    }
}
