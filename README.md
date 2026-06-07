# Workflow Orchestrator - V5.0.0 (Production Ready)

A distributed, failure-resilient, event-driven, and observable workflow orchestration engine with REST API.

**Current Release**: v5.0.0 (Phase 5 - REST API Layer)  
**Build Status**: ✅ SUCCESS  
**Test Coverage**: 139+ tests (all passing)  
**Java Version**: 21+  
**Framework**: Spring Boot 4.0.3

## 🚀 Key Features (Latest Release)

### Phase 5: REST API Layer (Current)
- **20+ REST Endpoints** (`/api/v1/`)
- **Event Submission API**: Single and batch event acceptance
- **Real-time Metrics API**: Success rates, routing times, distributions
- **Audit Trail API**: Historical event tracking with filtering
- **Trigger Management API**: Event-to-workflow trigger configuration
- **Production-Ready**: Spring Boot integration, error handling, proper versioning

### Phase 4: Observability & Monitoring
- Real-time Micrometer metrics
- Immutable audit trail with time-range queries
- Health status monitoring with thresholds
- Complete event lifecycle tracking

### Phase 3: Dynamic Event Routing
- Filter expression evaluation engine
- Dynamic event-to-workflow mapping
- Conditional trigger firing
- Advanced filtering (comparisons, logical operators)

### Phase 2: Event-Driven Architecture
- Asynchronous event-driven step execution
- Event timeout management
- Database-backed event persistence
- Event correlation and tracking

### Phase 1: Durable Execution Engine
- Fault-tolerant workflow execution with state persistence
- Pause/Resume capabilities
- Optimistic locking for concurrency
- Automatic crash recovery
- Graceful shutdown

## 📊 Architecture Overview

```
┌─────────────────────────────────────────────────────────────┐
│ REST API Layer (Phase 5)                                     │
│ - EventSubmissionController, MetricsController, etc.        │
└──────────┬──────────────────────────────────────────────────┘
           │
┌──────────▼──────────────────────────────────────────────────┐
│ Application Layer (workflow-app)                             │
│ - Spring Boot configuration, endpoints, serialization       │
└──────────┬──────────────────────────────────────────────────┘
           │
┌──────────▼──────────────────────────────────────────────────┐
│ Runtime & Event Layer (workflow-runtime)                    │
│ - Event handling, persistence, timeout management           │
└──────────┬──────────────────────────────────────────────────┘
           │
┌──────────▼──────────────────────────────────────────────────┐
│ Engine Layer (workflow-engine)                              │
│ - DurableExecutionEngine, ExecutionState, routing           │
└──────────┬──────────────────────────────────────────────────┘
           │
┌──────────▼──────────────────────────────────────────────────┐
│ API & Domain Layer (workflow-api)                           │
│ - Models, interfaces, DTOs                                   │
└──────────┬──────────────────────────────────────────────────┘
           │
┌──────────▼──────────────────────────────────────────────────┐
│ Infrastructure Layer (workflow-infrastructure)              │
│ - Observability, metrics, audit trails, utilities           │
└─────────────────────────────────────────────────────────────┘
```

## 🛠️ Getting Started

### Prerequisites
- JDK 21+
- Maven 3.8+
- PostgreSQL 12+ (or H2 for development)

### Building the Project

```bash
# Clone the repository
git clone https://github.com/Bharat2026/workflow-orchestrator.git
cd workflow-orchestrator

# Build all modules
mvn clean install

# Run tests
mvn test
```

### Running the Application

```bash
# Start the Spring Boot application
mvn spring-boot:run -pl workflow-app
```

The server will start on `http://localhost:8080`.

## 📡 REST API Quick Start

### Submit an Event
```bash
curl -X POST http://localhost:8080/api/v1/events \
  -H "Content-Type: application/json" \
  -d '{
    "type": "ORDER_CONFIRMED",
    "source": "order-service",
    "payload": { "orderId": "ORD-123" },
    "correlationId": "corr-abc-123"
  }'
```

### Get Metrics
```bash
curl http://localhost:8080/api/v1/metrics
```

### Query Audit Trail
```bash
curl http://localhost:8080/api/v1/audit/execution/{executionId}
```

### Create Event Trigger
```bash
curl -X POST http://localhost:8080/api/v1/triggers \
  -H "Content-Type: application/json" \
  -d '{
    "eventType": "ORDER_CONFIRMED",
    "workflowDefinitionId": "payment-workflow",
    "filters": { "minimumAmount": 100 }
  }'
```

## 📚 API Reference

See [API Documentation](docs/API.md) for full details.

### Quick Examples

**Check Config:**
```bash
curl http://localhost:8080/api/config
```

**Register Workflow:**
```bash
curl -X POST http://localhost:8080/api/workflows \
  -H "Content-Type: application/json" \
  -d '{
    "name": "demo-workflow",
    "steps": [
        { "id": "step1", "name": "Start", "type": "TASK", "config": {} },
        { "id": "step2", "name": "End", "type": "TASK", "config": {} }
    ],
    "transitions": [
        { "fromStepId": "step1", "toStepId": "step2" }
    ]
}'
```

**Start Execution:**
```bash
curl -X POST http://localhost:8080/api/workflows/demo-workflow/executions
```

**Check Status:**
```bash
curl http://localhost:8080/api/executions/{executionId}
```

## 🏗️ Architecture
The project follows **Clean Architecture** principles:
- **Core Domain**: Pure logic, zero framework dependencies.
- **Engine**: Orchestration and recovery coordination.
- **Runtime**: Execution models, repository implementations, and workers.
- **Infrastructure**: Persistence, logging, and retry adapters.
- **API**: REST controllers and DTOs.
- **App**: Spring Boot configuration and wiring.

See [V2_SCOPE.md](docs/V2_SCOPE.md) for the roadmap and feature status.

## 🧪 Testing
```bash
mvn test
```

## 📜 License
Internal Use Only.
