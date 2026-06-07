# V2 Architecture

## Hexagonal Structure

The platform follows a strict dependency rule:
`workflow-api` -> `workflow-runtime` -> `workflow-engine`

### 1. Workflow Engine (`workflow-engine`)
- **Role**: Pure core domain.
- **Dependencies**: None (Java SE only).
- **Components**:
  - `WorkflowDefinition`, `WorkflowStep`
  - `StepExecutor`, `TransitionResolver` interfaces
  - `StepContext`, `StepResult`

### 2. Workflow Runtime (`workflow-runtime`)
- **Role**: Execution lifecycle management.
- **Dependencies**: `workflow-engine`, JDBC/H2 (implementation detail).
- **Components**:
  - `WorkflowExecution`, `StepExecution` (Runtime models)
  - `DurableWorkflowEngine` (Implementation of `WorkflowEngine`)
  - `ExecutionRepository` (Interface)
  - `JdbcExecutionRepository`, `InMemoryExecutionRepository` (Adapters)
  - `RecoveryManager` (Crash recovery)

### 3. Workflow API (`workflow-api`)
- **Role**: Delivery mechanism (REST).
- **Dependencies**: `workflow-runtime`, Spring Web.
- **Components**:
  - `WorkflowController`
  - DTOs (`StartRequest`, `ExecutionResponse`)

### 4. Workflow App (`workflow-app`)
- **Role**: Bootstrap and configuration.
- **Dependencies**: All modules.
- **Components**:
  - `WorkflowApp` (Main class)
  - `AppConfig` (Bean wiring)
