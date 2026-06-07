package com.bharatkrishna.workfloworchestrator.core.expression;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for expressions in realistic workflow scenarios.
 * 
 * Tests expressions as they would be used in conditional branching,
 * where workflow state and step outputs are evaluated to make decisions.
 */
public class ExpressionIntegrationTest {
    
    private final ExpressionParser parser = new ExpressionParser();
    private final ExpressionEvaluator evaluator = new ExpressionEvaluator();
    private ExpressionContext context;
    
    @BeforeEach
    public void setUp() {
        context = new ExpressionContext();
    }
    
    // ===================== Order Processing Workflow =====================
    
    @Test
    public void testOrderProcessingWorkflow_ApprovalPath() {
        // Workflow: if (amount > 1000) then Manual Approval
        context.set("context.orderAmount", 1500);
        
        Expression expr = parser.parse("context.orderAmount > 1000");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "Order > 1000 should go to Manual Approval");
    }
    
    @Test
    public void testOrderProcessingWorkflow_AutoProcessPath() {
        // Workflow: if (amount <= 1000) then Auto Process
        context.set("context.orderAmount", 500);
        
        Expression expr = parser.parse("context.orderAmount <= 1000");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "Order <= 1000 should go to Auto Process");
    }
    
    @Test
    public void testOrderProcessingWorkflow_ComplexDecision() {
        // Workflow: if (amount > 1000 AND riskLevel == "HIGH") then Manual Approval
        context.set("context.orderAmount", 2000);
        context.set("context.riskLevel", "HIGH");
        
        Expression expr = parser.parse("context.orderAmount > 1000 && context.riskLevel == \"HIGH\"");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "Order > 1000 with HIGH risk should go to Manual Approval");
    }
    
    // ===================== User Registration Workflow =====================
    
    @Test
    public void testUserRegistrationWorkflow_AgeCheck() {
        // Workflow: if (age >= 18) then Send Verification
        context.set("context.userAge", 25);
        
        Expression expr = parser.parse("context.userAge >= 18");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "User >= 18 should proceed");
    }
    
    @Test
    public void testUserRegistrationWorkflow_AgeReject() {
        // Workflow: if (age < 18) then Reject
        context.set("context.userAge", 15);
        
        Expression expr = parser.parse("context.userAge < 18");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "User < 18 should be rejected");
    }
    
    // ===================== VIP Priority Workflow =====================
    
    @Test
    public void testVIPPriorityWorkflow_VIPPath() {
        // Workflow: if (vip && amount > 500) then Fast Track
        context.set("context.isVIP", true);
        context.set("context.amount", 1000);
        
        Expression expr = parser.parse("context.isVIP == true && context.amount > 500");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "VIP with amount > 500 should Fast Track");
    }
    
    @Test
    public void testVIPPriorityWorkflow_StandardPath() {
        // Workflow: if (!vip) then Standard Processing
        context.set("context.isVIP", false);
        
        Expression expr = parser.parse("!context.isVIP");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "Non-VIP should go Standard Processing");
    }
    
    // ===================== Payment Processing Workflow =====================
    
    @Test
    public void testPaymentProcessingWorkflow_DirectPayment() {
        // Workflow: if (status == "COMPLETED") then Mark Paid
        context.set("context.paymentStatus", "COMPLETED");
        
        Expression expr = parser.parse("context.paymentStatus == \"COMPLETED\"");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "COMPLETED status should mark as paid");
    }
    
    @Test
    public void testPaymentProcessingWorkflow_RetryPayment() {
        // Workflow: if (status == "FAILED" || status == "PENDING") then Retry
        context.set("context.paymentStatus", "FAILED");
        
        Expression expr = parser.parse("context.paymentStatus == \"FAILED\" || context.paymentStatus == \"PENDING\"");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "FAILED status should retry");
    }
    
    // ===================== Multi-Condition Workflow =====================
    
    @Test
    public void testComplexWorkflow_SeveralConditions() {
        // Complex business logic: 
        // if ((amount > 1000) && (vip == true || approved == true)) || amount > 5000
        context.set("context.orderAmount", 2000);
        context.set("context.isVIP", true);
        context.set("context.approved", false);
        
        Expression expr = parser.parse("(context.orderAmount > 1000 && (context.isVIP == true || context.approved == true)) || context.orderAmount > 5000");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "Complex condition should evaluate to true");
    }
    
    @Test
    public void testComplexWorkflow_MultipleConditionsAlternate() {
        // Same logic, different values - should fail first condition but pass second
        context.set("context.orderAmount", 3000);
        context.set("context.isVIP", false);
        context.set("context.approved", false);
        
        Expression expr = parser.parse("(context.orderAmount > 1000 && (context.isVIP == true || context.approved == true)) || context.orderAmount > 5000");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(false, result, "Both conditions should be false");
    }
    
    // ===================== String Status Workflow =====================
    
    @Test
    public void testStringStatusWorkflow_MultipleStates() {
        // if (status != "INITIAL") then Proceed
        context.set("context.status", "PROCESSING");
        
        Expression expr = parser.parse("context.status != \"INITIAL\"");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "PROCESSING != INITIAL should be true");
    }
    
    @Test
    public void testStringStatusWorkflow_ComplexStringLogic() {
        // if (status == "APPROVED" && (country == "US" || country == "CA")) then ship
        context.set("context.status", "APPROVED");
        context.set("context.country", "US");
        
        Expression expr = parser.parse("context.status == \"APPROVED\" && (context.country == \"US\" || context.country == \"CA\")");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "Should approve shipment");
    }
    
    // ===================== Numeric Thresholds =====================
    
    @Test
    public void testNumericThresholds_MultipleRanges() {
        // if (amount >= 1000 && amount < 5000) then Standard Approval
        context.set("context.amount", 2500);
        
        Expression expr = parser.parse("context.amount >= 1000 && context.amount < 5000");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "2500 is in range [1000, 5000)");
    }
    
    @Test
    public void testNumericThresholds_EdgeCase() {
        // Edge case: exactly at boundary
        context.set("context.amount", 1000);
        
        Expression expr = parser.parse("context.amount >= 1000 && context.amount < 5000");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "1000 is at lower boundary (inclusive)");
    }
    
    // ===================== Type Coercion Workflow =====================
    
    @Test
    public void testTypeCoercion_StringToNumber() {
        // Workflow handles amount as string but compares numerically
        context.set("context.amount", "2000");
        
        Expression expr = parser.parse("context.amount > 1000");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "String '2000' should compare > 1000 numerically");
    }
    
    @Test
    public void testTypeCoercion_BooleanToNumber() {
        // Workflow: if (hasDiscount == 1) where hasDiscount is a boolean
        // true converts to 1, false to 0
        context.set("context.hasDiscount", true);
        
        Expression expr = parser.parse("context.hasDiscount == 1");
        Object result = evaluator.evaluate(expr, context);
        
        assertEquals(true, result, "true should equal 1");
    }
    
    // ===================== Error Scenarios =====================
    
    @Test
    public void testErrorScenario_MissingVariable() {
        // Should throw error when variable not found
        assertThrows(ExpressionEvaluationException.class, () -> {
            Expression expr = parser.parse("context.unknownVariable > 100");
            evaluator.evaluate(expr, context);
        });
    }
    
    @Test
    public void testErrorScenario_InvalidComparison() {
        // Comparing incompatible types should throw error
        context.set("context.status", "PENDING");
        
        assertThrows(ExpressionEvaluationException.class, () -> {
            Expression expr = parser.parse("context.status < 100");
            evaluator.evaluate(expr, context);
        });
    }
    
    // ===================== Real-world Workflow Example =====================
    
    @Test
    public void testRealWorldWorkflow_ECommerceApproval() {
        // E-commerce order approval workflow:
        // 1. If order > $1000: need risk assessment
        // 2. If customer is VIP: fast track
        // 3. If approved by risk: process
        // 4. Otherwise: hold for manual review
        
        // Setup: High value order for VIP customer
        context.set("order.amount", 2500);
        context.set("customer.isVIP", true);
        context.set("riskAssessment.score", 0.3); // Low risk
        context.set("riskAssessment.approved", true);
        
        // Check if we should fast-track
        Expression fastTrackExpr = parser.parse("customer.isVIP == true || (order.amount > 1000 && riskAssessment.approved == true)");
        Object shouldFastTrack = evaluator.evaluate(fastTrackExpr, context);
        
        assertEquals(true, shouldFastTrack, "Should fast-track VIP with high order");
    }
}
