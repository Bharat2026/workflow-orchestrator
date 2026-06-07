# Codebase Improvements & Technical Debt

This document tracks suggested improvements, technical debt, and architectural enhancements for the Workflow Orchestrator project. Each item includes details on the impact, implementation plan, and current status.

## 1. Upgrade to Java 21 (LTS)

*   **Description**: Upgrade the project from Java 17 to Java 21.
*   **Impact/Benefit**:
    *   **Performance**: Java 21 introduces significant performance improvements over Java 17.
    *   **Language Features**: Access to Pattern Matching for switch (JEP 441), Record Patterns (JEP 440), and Sequenced Collections (JEP 431).
    *   **Concurrency**: Prerequisite for Virtual Threads (Project Loom).
    *   **Long-Term Support**: Java 21 is the latest LTS release, ensuring support and security updates for years.
*   **Implementation Plan**:
    1.  Update `pom.xml` properties `maven.compiler.source`, `maven.compiler.target`, and `java.version` to `21`.
    2.  Update GitHub Actions/CI configuration (if applicable) to use Java 21.
    3.  Verify all dependencies are compatible (Spring Boot 3.2.x is fully compatible).
*   **Status**: **Applied**
*   **Reasoning**: Essential for a modern, high-throughput orchestration engine.

## 2. Enable Virtual Threads (Project Loom)

*   **Description**: Configure Spring Boot to use Virtual Threads for handling requests.
*   **Impact/Benefit**:
    *   **Scalability**: Allows the application to handle thousands of concurrent requests/workflows with a fraction of the memory and CPU resources compared to platform threads.
    *   **Simplicity**: clearer code than reactive programming while achieving similar throughput.
*   **Implementation Plan**:
    1.  Ensure Java 21 upgrade is complete.
    2.  Add `spring.threads.virtual.enabled=true` to `application.properties`.
    3.  Verify that no `synchronized` blocks in critical paths are blocking virtual threads (pinning).
*   **Status**: **Applied**
*   **Reasoning**: High-impact feature for a workflow engine that handles many concurrent I/O-bound tasks.

## 3. Adopt Testcontainers for Integration Tests

*   **Description**: Replace H2/In-Memory database in integration tests with real PostgreSQL containers.
*   **Impact/Benefit**:
    *   **Reliability**: Ensures tests run against the same database engine as production, catching SQL dialect issues early.
    *   **Consistency**: Eliminates "works on my machine" issues related to database state.
*   **Implementation Plan**:
    1.  Add `org.testcontainers:testcontainers-postgresql` and `org.testcontainers:testcontainers-junit-jupiter` dependencies.
    2.  Create a base test class with `@Container` configuration.
    3.  Update existing integration tests to use the containerized database.
*   **Status**: **Applied / Ready for CI**
*   **Reasoning**: Critical for ensuring database interactions are correct before deployment.
*   **Note**: `AbstractIntegrationTest` is available. `ApiIntegrationTest` currently uses H2 for speed in local dev without Docker. To use Testcontainers, extend `AbstractIntegrationTest`.

## 4. Add ArchUnit Tests

*   **Description**: Implement architectural fitness functions using ArchUnit.
*   **Impact/Benefit**:
    *   **Maintainability**: Enforces architectural rules (e.g., "API layer cannot access Repository directly", "Domain model cannot depend on Spring").
    *   **Prevention**: Prevents "spaghetti code" and architectural drift as the codebase grows.
*   **Implementation Plan**:
    1.  Add `com.tngtech.archunit:archunit-junit5` dependency.
    2.  Create an `ArchitectureTest` class defining rules for layer separation and dependency direction.
*   **Status**: **Applied**
*   **Reasoning**: Keeps the codebase clean and modular over time.

## 5. Adopt MapStruct for DTO Mapping

*   **Description**: Use MapStruct for mapping between DTOs and Domain Models.
*   **Impact/Benefit**:
    *   **Productivity**: Reduces boilerplate code in adapters and controllers.
    *   **Performance**: Generates type-safe mapping code at compile time (faster than reflection-based mappers).
*   **Implementation Plan**:
    1.  Add `org.mapstruct:mapstruct` and `org.mapstruct:mapstruct-processor` dependencies.
    2.  Create Mapper interfaces for `WorkflowDefinition`, `WorkflowExecution`, etc.
    3.  Refactor `WorkflowEngineAdapter` to use the generated mappers.
*   **Status**: **Applied**
*   **Reasoning**: Simplifies data transformation logic.

## 6. Structured Concurrency (Future)

*   **Description**: Use Java 21's Structured Concurrency API for parallel task execution.
*   **Impact/Benefit**:
    *   **Robustness**: Simplifies error handling and cancellation of parallel tasks (e.g., parallel branches in a workflow).
    *   **Readability**: Makes concurrent code look like sequential code.
*   **Implementation Plan**:
    1.  Identify parallel execution patterns in Phase 2 (e.g., Parallel Gateway).
    2.  Implement using `StructuredTaskScope`.
*   **Status**: **Proposed (Future)**
*   **Reasoning**: Best practice for managing complex concurrent workflows.

## 7. Add Spring Actuator for Observability

*   **Description**: Enable Spring Boot Actuator to expose operational information about the running application (health, metrics, info, env, etc.).
*   **Impact/Benefit**:
    *   **Monitoring**: Provides health checks (liveness/readiness probes) for Kubernetes/Cloud deployments.
    *   **Metrics**: Exposes metrics (Micrometer) for Prometheus/Grafana integration.
    *   **Troubleshooting**: Allows runtime inspection of beans, configuration, and logs.
*   **Implementation Plan**:
    1.  Add `spring-boot-starter-actuator` dependency.
    2.  Configure exposure endpoints in `application.properties`.
*   **Status**: **Applied**
*   **Reasoning**: Critical for "production-grade" operations and monitoring.

## 8. Enterprise-Grade Idempotency

*   **Description**: Native support for idempotency keys to prevent duplicate workflow executions.
*   **Impact/Benefit**:
    *   **Reliability**: Guarantees exactly-once execution semantics for workflow triggers.
    *   **Safety**: Clients can safely retry API calls without side effects.
*   **Implementation Plan**:
    1.  Add `idempotencyKey` to `WorkflowExecution` model.
    2.  Enforce uniqueness at the database level.
    3.  Expose via API.
*   **Status**: **Applied**
*   **Reasoning**: Essential for distributed systems and payment/order processing workflows.

## 9. Priority Queues (V3 Candidate)

*   **Description**: Prioritize critical workflows over background tasks.
*   **Impact/Benefit**:
    *   **QoS**: Ensures high-priority business processes (e.g., payments) are not blocked by bulk batch jobs.
*   **Implementation Plan**:
    1.  Add `priority` column to `workflow_executions`.
    2.  Update `WorkflowPoller` query to sort by priority DESC, then created_at ASC.
*   **Status**: **Planned (V3)**
*   **Reasoning**: Key differentiator for enterprise workflow engines.

## 10. Workflow Visualization API (V3 Candidate)

*   **Description**: Expose workflow graph structure for UI rendering.
*   **Impact/Benefit**:
    *   **UX**: Allows operators to "see" the workflow path.
*   **Implementation Plan**:
    1.  Add `/api/workflows/{id}/graph` endpoint.
    2.  Return nodes/edges JSON compatible with React Flow / Mermaid.
*   **Status**: **Planned (V3)**
*   **Reasoning**: Improves developer experience and debugging.
