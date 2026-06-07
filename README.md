# Workflow Orchestrator - V2 (Production Ready)

A distributed, failure-resilient, and observable workflow orchestration engine.

## 🚀 V2 Features
- **Asynchronous Workers**: Non-blocking execution with poll-based task distribution.
- **Production Hardened**: 
    - Safe polling with database locking.
    - Automatic crash recovery.
    - Graceful shutdown.
    - Heartbeat mechanism for long-running tasks.
- **Observability**: 
    - Structured logging (MDC).
    - Detailed execution audit trail.
    - Real-time Micrometer metrics.
- **Operational Control**:
    - Pause, Resume, and Cancel workflows via API.
    - Configuration management via `application.properties`.
    - DLQ for failed steps.

## 🛠️ Getting Started

### Prerequisites
- JDK 17+
- Maven 3.8+

### Running the Application
The application is a standard Spring Boot service.

```bash
mvn clean install
mvn spring-boot:run -pl workflow-app
```

The server will start on `http://localhost:8080`.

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
