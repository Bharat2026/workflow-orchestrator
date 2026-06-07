# V2 Implementation Plan

## Overview
Checklist to transform the core engine into a V2 Platform.

## 1. Setup & Configuration
- [ ] **Add Dependencies**: Spring Boot Starter Web, Swagger UI.
- [ ] **Configure Context**: Move `Main.java` setup into Spring `@Configuration` beans.
- [ ] **Database**: Ensure JDBC/H2 setup works within Spring's `DataSource` configuration.

## 2. API Layer Development
- [ ] **Create DTOs**: `WorkflowExecutionResponse`, `StepExecutionResponse`, `StartWorkflowRequest`.
- [ ] **Create WorkflowController**: Endpoints for listing definitions.
- [ ] **Create ExecutionController**: Endpoints for starting/querying executions.
- [ ] **Exception Handling**: Global `@ControllerAdvice` for consistent error responses.

## 3. Service Layer
- [ ] **WorkflowService**: Bridge `WorkflowRegistry` and `WorkflowEngine`.
- [ ] **ExecutionService**: Bridge `ExecutionRepository` and `RecoveryManager`.

## 4. Documentation & Verification
- [ ] **Swagger Setup**: Verify API docs are generated at `/swagger-ui.html`.
- [ ] **Integration Tests**: Verify end-to-end API flows using `MockMvc` or `TestRestTemplate`.
- [ ] **User Guide**: Update `README.md` with instructions on how to run the API server.

## 5. Clean Up
- [ ] **Deprecate Old Main**: Ensure the old CLI runner is either removed or kept as a legacy option.
- [ ] **Review Code**: Ensure package structure aligns with new layers (`web`, `service`, `dto`).
