# V2 Architecture Design: Platform Layer

## Overview
This document outlines the architectural changes needed to expose the V1 Core Engine as a usable platform.

## Layered Architecture
We will introduce a standard 3-layer architecture above the core engine.

### 1. Presentation Layer (API)
- **Responsibility**: Handle HTTP requests, validation, and JSON serialization.
- **Components**:
    - `WorkflowController`: Manage definitions and instances.
    - `ExecutionController`: Manage executions (start, stop, query).
    - `DTOs`: Simple POJOs for request/response payloads (e.g., `StartWorkflowRequest`, `WorkflowExecutionResponse`).
    - **Global Exception Handler**: Map `WorkflowValidationException` to HTTP 400, etc.

### 2. Service Layer (Orchestration)
- **Responsibility**: Transaction boundaries, DTO <-> Domain mapping, and high-level orchestration.
- **Components**:
    - `WorkflowService`: Wrapper around `WorkflowRegistry` and `WorkflowEngine`.
    - `ExecutionService`: Wrapper around `ExecutionRepository` and `RecoveryManager`.
    - **Why?**: The Core Engine should remain pure. The Service layer adapts it to the web world.

### 3. Core Engine (Existing V1)
- **Status**: Stable. No changes required to core logic.
- **Integration**: Injected into the Service Layer.

## Data Flow Example: Start Workflow
1.  **User**: `POST /api/v1/workflows/order-process/start` (JSON payload)
2.  **Controller**: Validates JSON, calls `WorkflowService.startWorkflow("order-process", payload)`.
3.  **Service**:
    - Looks up `WorkflowDefinition` in `WorkflowRegistry`.
    - Calls `WorkflowEngine.start(definition)`.
    - Converts the resulting `WorkflowExecution` domain object into a `WorkflowExecutionResponse` DTO.
4.  **Controller**: Returns `201 Created` with the DTO.

## Key Design Decisions
1.  **Spring Boot Integration**: We will wrap the existing lightweight engine in a Spring Boot application context.
2.  **DTO Pattern**: We will strictly separate API models from Domain models to allow independent evolution.
3.  **Stateless API**: The API layer will be stateless; all state remains in the database.
