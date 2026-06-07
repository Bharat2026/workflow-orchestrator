package com.bharatkrishna.workfloworchestrator.core.expression;

import java.util.Objects;

/**
 * Represents a lexical token in an expression.
 * 
 * Used by the Lexer to tokenize expressions and by the Parser to build AST.
 * Supports: identifiers, literals (string/number/boolean), operators, delimiters.
 */
public class Token {
    
    /**
     * Token types supported by the expression language.
     */
    public enum Type {
        // Literals
        NUMBER,
        STRING,
        BOOLEAN,
        NULL,
        
        // Identifiers and operators
        IDENTIFIER,
        DOT,
        
        // Comparison operators
        EQ,           // ==
        NE,           // !=
        LT,           // <
        LE,           // <=
        GT,           // >
        GE,           // >=
        
        // Logical operators
        AND,          // &&
        OR,           // ||
        NOT,          // !
        
        // Delimiters
        LPAREN,       // (
        RPAREN,       // )
        
        // Special
        EOF
    }
    
    private final Type type;
    private final Object value;
    private final int position;
    
    /**
     * Creates a token.
     * 
     * @param type Token type
     * @param value Token value (can be null for operators/delimiters)
     * @param position Position in source string
     */
    public Token(Type type, Object value, int position) {
        this.type = type;
        this.value = value;
        this.position = position;
    }
    
    public Type getType() {
        return type;
    }
    
    public Object getValue() {
        return value;
    }
    
    public int getPosition() {
        return position;
    }
    
    /**
     * Gets the token value as a string.
     * Used for debugging and error messages.
     */
    public String getValueAsString() {
        if (value == null) {
            return type.toString();
        }
        return value.toString();
    }
    
    @Override
    public String toString() {
        return String.format("Token(%s:%s@%d)", type, getValueAsString(), position);
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Token)) return false;
        Token token = (Token) o;
        return position == token.position &&
                type == token.type &&
                Objects.equals(value, token.value);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(type, value, position);
    }
}
