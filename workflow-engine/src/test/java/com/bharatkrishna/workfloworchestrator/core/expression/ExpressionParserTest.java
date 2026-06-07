package com.bharatkrishna.workfloworchestrator.core.expression;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for lexer and parser (tokenization and parsing phases).
 */
public class ExpressionParserTest {
    
    private final ExpressionParser parser = new ExpressionParser();
    
    // ===================== Literal Tests =====================
    
    @Test
    public void testParseLiteralNumber() {
        Expression expr = parser.parse("42");
        assertInstanceOf(Expression.Literal.class, expr);
        Number val = (Number) ((Expression.Literal) expr).getValue();
        assertEquals(42, val.longValue());
    }
    
    @Test
    public void testParseLiteralDecimalNumber() {
        Expression expr = parser.parse("3.14");
        assertInstanceOf(Expression.Literal.class, expr);
        assertEquals(3.14, ((Expression.Literal) expr).getValue());
    }
    
    @Test
    public void testParseLiteralString() {
        Expression expr = parser.parse("\"hello\"");
        assertInstanceOf(Expression.Literal.class, expr);
        assertEquals("hello", ((Expression.Literal) expr).getValue());
    }
    
    @Test
    public void testParseLiteralBoolean() {
        Expression expr = parser.parse("true");
        assertInstanceOf(Expression.Literal.class, expr);
        assertEquals(true, ((Expression.Literal) expr).getValue());
    }
    
    @Test
    public void testParseLiteralNull() {
        Expression expr = parser.parse("null");
        assertInstanceOf(Expression.Literal.class, expr);
        assertNull(((Expression.Literal) expr).getValue());
    }
    
    // ===================== Variable Access Tests =====================
    
    @Test
    public void testParseSimpleVariable() {
        Expression expr = parser.parse("amount");
        assertInstanceOf(Expression.VariableAccess.class, expr);
        assertEquals("amount", ((Expression.VariableAccess) expr).getVariableName());
    }
    
    @Test
    public void testParseNestedVariable() {
        Expression expr = parser.parse("context.amount");
        assertInstanceOf(Expression.VariableAccess.class, expr);
        assertEquals("context.amount", ((Expression.VariableAccess) expr).getVariableName());
    }
    
    @Test
    public void testParseDeeplyNestedVariable() {
        Expression expr = parser.parse("context.user.email");
        assertInstanceOf(Expression.VariableAccess.class, expr);
        assertEquals("context.user.email", ((Expression.VariableAccess) expr).getVariableName());
    }
    
    // ===================== Comparison Operator Tests =====================
    
    @Test
    public void testParseEqualsComparison() {
        Expression expr = parser.parse("amount == 1000");
        assertInstanceOf(Expression.BinaryOp.class, expr);
        Expression.BinaryOp binOp = (Expression.BinaryOp) expr;
        assertEquals(Token.Type.EQ, binOp.getOperator());
    }
    
    @Test
    public void testParseGreaterThanComparison() {
        Expression expr = parser.parse("amount > 1000");
        assertInstanceOf(Expression.BinaryOp.class, expr);
        Expression.BinaryOp binOp = (Expression.BinaryOp) expr;
        assertEquals(Token.Type.GT, binOp.getOperator());
    }
    
    @Test
    public void testParseComplexComparison() {
        Expression expr = parser.parse("context.amount >= 1000");
        assertInstanceOf(Expression.BinaryOp.class, expr);
        Expression.BinaryOp binOp = (Expression.BinaryOp) expr;
        assertEquals(Token.Type.GE, binOp.getOperator());
    }
    
    // ===================== Logical Operator Tests =====================
    
    @Test
    public void testParseAndOperator() {
        Expression expr = parser.parse("a > 1000 && b == true");
        assertInstanceOf(Expression.BinaryOp.class, expr);
        Expression.BinaryOp binOp = (Expression.BinaryOp) expr;
        assertEquals(Token.Type.AND, binOp.getOperator());
    }
    
    @Test
    public void testParseOrOperator() {
        Expression expr = parser.parse("status == 'PENDING' || status == 'DRAFT'");
        assertInstanceOf(Expression.BinaryOp.class, expr);
        Expression.BinaryOp binOp = (Expression.BinaryOp) expr;
        assertEquals(Token.Type.OR, binOp.getOperator());
    }
    
    @Test
    public void testParseNotOperator() {
        Expression expr = parser.parse("!approved");
        assertInstanceOf(Expression.UnaryOp.class, expr);
        Expression.UnaryOp unaryOp = (Expression.UnaryOp) expr;
        assertEquals(Token.Type.NOT, unaryOp.getOperator());
    }
    
    @Test
    public void testParseComplexBooleanExpression() {
        Expression expr = parser.parse("amount > 1000 && approved == true || vip == false");
        assertInstanceOf(Expression.BinaryOp.class, expr);
    }
    
    // ===================== Parentheses Tests =====================
    
    @Test
    public void testParseParentheses() {
        Expression expr = parser.parse("(amount > 1000)");
        assertInstanceOf(Expression.BinaryOp.class, expr);
    }
    
    @Test
    public void testParseComplexParentheses() {
        Expression expr = parser.parse("(amount > 1000) && (status == 'PENDING')");
        assertInstanceOf(Expression.BinaryOp.class, expr);
    }
    
    // ===================== Error Cases =====================
    
    @Test
    public void testParseErrorUnmatchedParen() {
        assertThrows(ExpressionParseException.class, () -> parser.parse("(amount > 1000"));
    }
    
    @Test
    public void testParseErrorInvalidToken() {
        assertThrows(ExpressionParseException.class, () -> parser.parse("amount & 1000"));
    }
    
    @Test
    public void testParseErrorUnexpectedEnd() {
        assertThrows(ExpressionParseException.class, () -> parser.parse("amount >"));
    }
    
    @Test
    public void testParseErrorInvalidLiteral() {
        assertThrows(ExpressionParseException.class, () -> parser.parse("@invalid"));
    }
    
    @Test
    public void testParseErrorExtraTokensAfterExpression() {
        assertThrows(ExpressionParseException.class, () -> parser.parse("42 extra"));
    }
}
