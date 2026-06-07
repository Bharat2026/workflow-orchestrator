package com.bharatkrishna.workfloworchestrator.core.expression;

import java.util.ArrayList;
import java.util.List;

/**
 * Lexer for the expression language.
 * 
 * Tokenizes expression strings into a stream of tokens.
 * Handles: identifiers, literals (string/number/boolean), operators, delimiters.
 * 
 * Grammar:
 *   - Identifiers: [a-zA-Z_][a-zA-Z0-9_]*
 *   - Numbers: [0-9]+ (optional decimal point and digits)
 *   - Strings: "..." or '...'
 *   - Booleans: true, false
 *   - Operators: ==, !=, <, <=, >, >=, &&, ||, !, .
 *   - Delimiters: (, )
 */
public class Lexer {
    
    private final String input;
    private int position = 0;
    private final List<Token> tokens = new ArrayList<>();
    
    public Lexer(String input) {
        this.input = input != null ? input : "";
    }
    
    /**
     * Tokenizes the input string.
     * 
     * @return List of tokens
     * @throws ExpressionParseException if lexing fails
     */
    public List<Token> tokenize() {
        tokens.clear();
        position = 0;
        
        while (position < input.length()) {
            skipWhitespace();
            
            if (position >= input.length()) {
                break;
            }
            
            char ch = input.charAt(position);
            
            if (ch == '(') {
                tokens.add(new Token(Token.Type.LPAREN, null, position));
                position++;
            } else if (ch == ')') {
                tokens.add(new Token(Token.Type.RPAREN, null, position));
                position++;
            } else if (ch == '.') {
                tokens.add(new Token(Token.Type.DOT, null, position));
                position++;
            } else if (ch == '!') {
                if (position + 1 < input.length() && input.charAt(position + 1) == '=') {
                    tokens.add(new Token(Token.Type.NE, null, position));
                    position += 2;
                } else {
                    tokens.add(new Token(Token.Type.NOT, null, position));
                    position++;
                }
            } else if (ch == '=') {
                if (position + 1 < input.length() && input.charAt(position + 1) == '=') {
                    tokens.add(new Token(Token.Type.EQ, null, position));
                    position += 2;
                } else {
                    throw new ExpressionParseException("Invalid operator: '" + ch + "' at position " + position);
                }
            } else if (ch == '<') {
                if (position + 1 < input.length() && input.charAt(position + 1) == '=') {
                    tokens.add(new Token(Token.Type.LE, null, position));
                    position += 2;
                } else {
                    tokens.add(new Token(Token.Type.LT, null, position));
                    position++;
                }
            } else if (ch == '>') {
                if (position + 1 < input.length() && input.charAt(position + 1) == '=') {
                    tokens.add(new Token(Token.Type.GE, null, position));
                    position += 2;
                } else {
                    tokens.add(new Token(Token.Type.GT, null, position));
                    position++;
                }
            } else if (ch == '&') {
                if (position + 1 < input.length() && input.charAt(position + 1) == '&') {
                    tokens.add(new Token(Token.Type.AND, null, position));
                    position += 2;
                } else {
                    throw new ExpressionParseException("Invalid operator: '&' at position " + position);
                }
            } else if (ch == '|') {
                if (position + 1 < input.length() && input.charAt(position + 1) == '|') {
                    tokens.add(new Token(Token.Type.OR, null, position));
                    position += 2;
                } else {
                    throw new ExpressionParseException("Invalid operator: '|' at position " + position);
                }
            } else if (ch == '"') {
                tokenizeString('"');
            } else if (ch == '\'') {
                tokenizeString('\'');
            } else if (isDigit(ch)) {
                tokenizeNumber();
            } else if (isIdentifierStart(ch)) {
                tokenizeIdentifierOrKeyword();
            } else {
                throw new ExpressionParseException("Unexpected character: '" + ch + "' at position " + position);
            }
        }
        
        tokens.add(new Token(Token.Type.EOF, null, position));
        return tokens;
    }
    
    private void skipWhitespace() {
        while (position < input.length() && Character.isWhitespace(input.charAt(position))) {
            position++;
        }
    }
    
    private void tokenizeString(char quote) {
        int start = position;
        position++; // skip opening quote
        StringBuilder sb = new StringBuilder();
        
        while (position < input.length() && input.charAt(position) != quote) {
            if (input.charAt(position) == '\\' && position + 1 < input.length()) {
                // Handle escape sequences
                position++;
                char next = input.charAt(position);
                switch (next) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': sb.append('\r'); break;
                    case '\\': sb.append('\\'); break;
                    case '"': sb.append('"'); break;
                    case '\'': sb.append('\''); break;
                    default: sb.append(next);
                }
            } else {
                sb.append(input.charAt(position));
            }
            position++;
        }
        
        if (position >= input.length()) {
            throw new ExpressionParseException("Unterminated string at position " + start);
        }
        
        position++; // skip closing quote
        tokens.add(new Token(Token.Type.STRING, sb.toString(), start));
    }
    
    private void tokenizeNumber() {
        int start = position;
        StringBuilder sb = new StringBuilder();
        
        // Consume digits before decimal
        while (position < input.length() && isDigit(input.charAt(position))) {
            sb.append(input.charAt(position));
            position++;
        }
        
        // Handle decimal point
        if (position < input.length() && input.charAt(position) == '.') {
            if (position + 1 < input.length() && isDigit(input.charAt(position + 1))) {
                sb.append(input.charAt(position));
                position++;
                
                // Consume digits after decimal
                while (position < input.length() && isDigit(input.charAt(position))) {
                    sb.append(input.charAt(position));
                    position++;
                }
            }
        }
        
        String numStr = sb.toString();
        try {
            Object value = numStr.contains(".") ? Double.parseDouble(numStr) : Long.parseLong(numStr);
            tokens.add(new Token(Token.Type.NUMBER, value, start));
        } catch (NumberFormatException e) {
            throw new ExpressionParseException("Invalid number: " + numStr + " at position " + start);
        }
    }
    
    private void tokenizeIdentifierOrKeyword() {
        int start = position;
        StringBuilder sb = new StringBuilder();
        
        while (position < input.length() && isIdentifierPart(input.charAt(position))) {
            sb.append(input.charAt(position));
            position++;
        }
        
        String value = sb.toString();
        
        // Check for keywords
        Token.Type type = Token.Type.IDENTIFIER;
        Object tokenValue = value;
        
        if ("true".equals(value)) {
            type = Token.Type.BOOLEAN;
            tokenValue = true;
        } else if ("false".equals(value)) {
            type = Token.Type.BOOLEAN;
            tokenValue = false;
        } else if ("null".equals(value)) {
            type = Token.Type.NULL;
            tokenValue = null;
        }
        
        tokens.add(new Token(type, tokenValue, start));
    }
    
    private boolean isDigit(char ch) {
        return ch >= '0' && ch <= '9';
    }
    
    private boolean isIdentifierStart(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || ch == '_';
    }
    
    private boolean isIdentifierPart(char ch) {
        return isIdentifierStart(ch) || isDigit(ch);
    }
}
