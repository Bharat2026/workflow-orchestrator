# Changelog

All notable changes to the Workflow Orchestrator project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [5.0.0] - 2026-04-20 - Phase 5: REST API Layer

### Added
- **EventSubmissionController**: REST endpoints for event submission (single and batch)
  - `POST /api/v1/events` - Submit single event
  - `POST /api/v1/events/batch` - Batch event submission
  - `GET /api/v1/events` - Query events by type
  - `GET /api/v1/events/{eventId}` - Retrieve specific event
  - `GET /api/v1/events/health` - Health check

- **MetricsController**: REST endpoints for real-time metrics
  - `GET /api/v1/metrics` - Full metrics snapshot
  - `GET /api/v1/metrics/event-distribution` - Event type breakdown
  - `GET /api/v1/metrics/workflow-distribution` - Workflow distribution
  - `GET /api/v1/metrics/health` - Health status with threshold checks

- **AuditTrailController**: REST endpoints for audit trail queries
  - `GET /api/v1/audit` - All audit entries
  - `GET /api/v1/audit/execution/{executionId}` - Execution trace
  - `GET /api/v1/audit/event/{eventId}` - Event trace
  - `GET /api/v1/audit/since?timestamp=...` - Time-range queries
  - `DELETE /api/v1/audit` - Clear audit trail (admin)
  - `GET /api/v1/audit/health` - Health status

- **EventTriggerController**: REST endpoints for trigger management
  - `POST /api/v1/triggers` - Create trigger
  - `GET /api/v1/triggers` - List all triggers
  - `GET /api/v1/triggers/{id}` - Get specific trigger
  - `GET /api/v1/triggers/by-event/{eventType}` - Filter by event
  - `GET /api/v1/triggers/by-workflow/{workflowId}` - Filter by workflow
  - `PUT /api/v1/triggers/{id}` - Update trigger
  - `DELETE /api/v1/triggers/{id}` - Delete trigger

- **Data Transfer Objects** (DTOs):
  - `EventSubmissionRequest` - Event submission with metadata
  - `EventResponse` - Standardized event response format
  - `EventBatchRequest` - Batch submission request
  - `MetricsResponse` - Metrics snapshot response
  - `EventTriggerRequest` - Trigger creation/update request

- **Unit Tests**: 52 tests covering all REST controllers
  - `EventSubmissionControllerTest` (11 tests)
  - `MetricsControllerTest` (12 tests)
  - `AuditTrailControllerTest` (12 tests)
  - `EventTriggerControllerTest` (17 tests)

- **Documentation**:
  - `PHASE5_COMPLETION_REPORT.md` - Detailed Phase 5 specification
  - API endpoint reference with examples
  - Request/response format documentation

### Changed
- Updated `workflow-app/pom.xml` to include `workflow-infrastructure` dependency
- All controllers placed in `api.controller` package for architectural compliance
- DTOs use Lombok `@Data` and `@Builder` for clean code

### Fixed
- MetricsSnapshot method call (getTotalTriggersMatched instead of getTotalWorkflowsTriggered)
- Package organization for architecture test compliance

### Technical Details
- Framework: Spring Boot 4.0.3
- Serialization: Jackson with Lombok
- REST Versioning: `/api/v1/` semantic versioning
- Build Status: SUCCESS
- Test Coverage: 52/52 ✅

---

## [3.5.0] - 2026-04-19 - Phase 4: Observability & Monitoring

### Added
- **EventMetrics**: Real-time event processing metrics
  - Total events received, processed, failed tracking
  - Success/failure rate calculations
  - Average and max routing times
  - Snapshot-based metric capture

- **EventAuditTrail**: Immutable event audit logging
  - Complete event lifecycle tracking
  - Execution and event-based filtering
  - Time-range queries
  - AdminAPI for trail management

- **AuditEntry**: Detailed audit record model
  - Timestamp, executionId, eventId tracking
  - Action logging (EVENT_RECEIVED, ROUTING_DECISION, etc.)
  - Metadata storage for debugging

- **MetricsSnapshot**: Point-in-time metrics capture
  - Calculated metrics (average triggers per event, failure rate)
  - Health thresholds
  - Serializable snapshot format

- **Unit Tests**: 22 tests for observability layer
  - MetricsSnapshot calculations
  - Audit trail operations
  - Edge case handling

### Changed
- Enhanced observability with distributed metric tracking
- Audit storage using H2/PostgreSQL

### Technical Details
- Build Status: SUCCESS
- Infrastructure Tests: 35 (previous) + 22 (Phase 4) = 57 total
- Test Coverage: Comprehensive metrics and audit trail testing

---

## [3.0.0] - 2026-04-18 - Phase 3: Dynamic Event Routing

### Added
- **FilterExpressionEvaluator**: Parse and evaluate filter expressions
  - Support for comparison operators (==, !=, <, >, <=, >=)
  - Logical operators (&&, ||)
  - Parenthetical grouping
  - Type inference and conversion

- **EventRoutingEngine**: Dynamic event-to-workflow routing
  - Match events against trigger filters
  - Multi-filter evaluation with conjunction/disjunction
  - Trigger firing logic
  - Performance tracking

- **EventTrigger Domain Model**: Trigger definition
  - Event type to workflow mapping
  - Filter expression storage
  - Versioning for optimistic locking

- **Unit Tests**: 18 tests for routing logic
  - Filter expression parsing and evaluation
  - Trigger matching scenarios
  - Edge cases and error handling

### Changed
- Event handling now supports dynamic routing rules
- Trigger-based workflow invocation

### Technical Details
- Build Status: SUCCESS
- Infrastructure Tests: 25 (previous) + 8 (Phase 2.5) + 11 (Phase 3) = 44 total

---

## [2.0.0] - 2026-04-17 - Phase 2: Event-Driven Handlers

### Added
- **WaitForEventStepHandler**: Async step execution
  - Pause workflow pending external events
  - Event matching and correlation
  - Timeout handling

- **EventTimeoutPoller**: Monitor waiting events
  - Periodic polling for timeout events
  - Automatic timeout handling
  - Status updates

- **Event Domain Model**: Complete event lifecycle
  - Event object with metadata (id, type, source, payload)
  - Event status tracking (PENDING, RECEIVED, PROCESSED, FAILED, TIMEOUT)
  - Correlation ID for event flow tracking

- **EventRepository**: Persistent event storage
  - JDBC-based persistence
  - H2 and PostgreSQL support
  - Query capabilities

- **Integration Tests**: 18 scenarios
  - 3 test classes with comprehensive coverage
  - End-to-end event processing flows
  - Integration with execution engine

### Changed
- Execution engine now supports event-driven step execution
- Database-backed event storage

### Technical Details
- Build Status: SUCCESS
- Database Support: H2, PostgreSQL
- Connection Pooling: HikariCP
- Infrastructure Tests: 25 (Phase 1) + 8 (Phase 2.5) = 33 total

---

## [1.0.0] - 2026-04-16 - Phase 1: Core Execution Engine

### Added
- **DurableExecutionEngine**: Fault-tolerant workflow execution
  - Execute workflow definitions with state persistence
  - Pause and resume capabilities
  - Database-backed state management

- **ExecutionState Model**: Complete execution lifecycle
  - States: PENDING, RUNNING, PAUSED, COMPLETED, FAILED
  - Version tracking for optimistic locking
  - Execution context and metadata

- **Step Execution Framework**: Reusable step handlers
  - Step handler interface and implementations
  - Error handling and recovery
  - Retry policies with exponential backoff

- **State Persistence**: JDBC-based storage
  - H2 and PostgreSQL database support
  - Connection pooling with HikariCP
  - Transaction management

- **Unit Tests**: 25+ tests
  - Engine core functionality
  - State management and persistence
  - Error handling and recovery
  - Recovery scenarios

### Technical Details
- Framework: Spring Boot 4.0.3
- Database: H2 (development), PostgreSQL (production)
- Connection Pool: HikariCP
- Build Status: SUCCESS

---

## [0.0.0] - 2026-04-15 - Project Initialization

### Added
- Maven multi-module project structure
  - `workflow-api`: Entity models and interfaces
  - `workflow-engine`: Core execution logic
  - `workflow-runtime`: Runtime support and persistence
  - `workflow-app`: Spring Boot application
  - `workflow-infrastructure`: Cross-cutting concerns

- Dependencies:
  - Spring Boot 4.0.3 with Web and Actuator
  - H2 and PostgreSQL databases
  - Lombok for boilerplate reduction
  - Jackson for JSON serialization
  - JUnit 5 and Mockito for testing
  - HikariCP for connection pooling

- Initial documentation:
  - Architecture documentation
  - API design specifications
  - Data model definitions
  - ADRs (Architecture Decision Records)

- `.gitignore` configuration for Java/Maven projects

### Technical Details
- Language: Java 21
- Build Tool: Maven 3.8+
- Framework: Spring Boot 4.0.3
- Testing: JUnit 5, Mockito

---

## Unreleased (Phase 6: Dashboard UI)

### Planned
- Web-based dashboard for workflow monitoring
- Real-time metrics visualization
- Event submission UI
- Audit trail timeline view
- Trigger configuration interface
- Workflow execution tracking
- WebSocket-based real-time updates

---

## Statistics

### By Phase
| Phase | Version | Focus | Tests | Status |
|-------|---------|-------|-------|--------|
| 1 | 1.0.0 | Core Engine | 25+ | ✅ |
| 2 | 2.0.0 | Event Handlers | 22+ | ✅ |
| 2.5 | 2.0.0 | Integration | 8 | ✅ |
| 3 | 3.0.0 | Routing | 18 | ✅ |
| 4 | 3.5.0 | Observability | 22 | ✅ |
| 5 | 5.0.0 | REST API | 52 | ✅ |
| **Total** | | | **139+** | **✅** |

### Code Metrics
- **Total Lines of Code**: ~15,000+
- **Total Test Lines**: ~8,000+
- **Test Coverage**: Comprehensive across all modules
- **Modules**: 5 Maven modules
- **Controllers**: 4 REST endpoints
- **Database Tables**: 5+ (ExecutionState, Event, Trigger, etc.)

---

## Platform Support

- **Java**: 21+
- **Spring Boot**: 4.0.3+
- **Databases**: H2 (dev), PostgreSQL (prod)
- **Build**: Maven 3.8+
- **Testing**: JUnit 5, Mockito

---

## How to Contribute

1. Create a feature branch from the appropriate release branch
2. Make meaningful commits with clear messages
3. Include unit tests for all new code
4. Submit a pull request with detailed description

## License

This project is licensed under the MIT License - see LICENSE file for details.

---

**Last Updated**: 2026-04-20  
**Maintained By**: Bharat Krishna  
**Repository**: https://github.com/Bharat2026/workflow-orchestrator
