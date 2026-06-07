# ADR 002: JDBC Persistence with H2

## Status
Accepted

## Context
V1 requires a persistent store for workflow execution state. The storage layer must be reliable but also easy to set up for local development and tests.

## Decision
10→Use JDBC as the persistence abstraction with H2 as the default file-based database.
11→- `ExecutionRepository` interface defines the core domain's persistence needs.
12→- `JdbcExecutionRepository` provides the infrastructure implementation using raw SQL and `MERGE INTO` for idempotency.
13→- H2 is chosen for its zero-config setup and support for file-based storage.
14→
15→## Changelog
16→
17→### 2025-12-31: Persistence Layer Hardening with Internal Retries
18→*   **Description**: Implemented `runWithRetry` and `runWithRetryResult` wrappers for all JDBC operations.
19→*   **Reason**: Optimization and stability enhancement to handle transient database connectivity issues.
20→*   **Affected Components**: `JdbcExecutionRepository`
21→*   **Associated Tests**: Verified via existing `DurableWorkflowEngineTest` suite.
22→*   **Potential Impact**: Increased reliability of state persistence during high-load or transient DB unavailability.
23→
24→## Consequences
- **Pros**:
    - Portability: JDBC allows switching to PostgreSQL or MySQL later.
    - Simplicity: No heavy ORM (like Hibernate) required for V1's simple schema.
    - Testability: H2 works perfectly in unit and integration tests.
- **Cons**:
    - Scalability: H2 is not suitable for high-concurrency production workloads (to be replaced in V2).
    - Manual Mapping: SQL queries must be maintained manually.
