# V2 Vision: From Library to Platform

## Goal
Transform the core workflow engine from an embedded library into a standalone, usable platform accessible via REST APIs.

## Why V2?
- **Accessibility**: Users shouldn't need to write Java code to trigger workflows.
- **Integration**: External systems (UI, Mobile Apps, CLI) need to interact with the engine.
- **Usability**: Provide a clear surface area for managing workflows.

## Key Deliverables
1.  **REST API Layer**: Standard HTTP endpoints for workflow management.
2.  **DTO Strategy**: Decouple internal domain models from external API contracts.
3.  **Service Layer**: Business logic orchestration (Transaction management, DTO mapping).
4.  **Documentation**: Swagger/OpenAPI for easy integration.

## Architecture Shift
- **Current (V1)**: `Main.java` -> `WorkflowEngine` -> `Repository`
- **Future (V2)**: `REST Controller` -> `Service Layer` -> `WorkflowEngine` -> `Repository`

## Technology Stack
- **Framework**: Spring Boot 3 (Web Starter)
- **Documentation**: Springdoc OpenAPI (Swagger UI)
- **Serialization**: Jackson (JSON)
