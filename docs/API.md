# API Reference

The Workflow Orchestrator exposes a REST API for managing definitions, executions, and configuration.

## Base URL
`http://localhost:8080`

## Workflows

### 1. Register a Workflow
Register a new workflow definition.
- **Endpoint**: `POST /api/workflows`
- **Body**:
  ```json
  {
      "name": "my-workflow",
      "steps": [
          { "id": "step1", "name": "Start", "type": "TASK", "config": {} },
          { "id": "step2", "name": "End", "type": "TASK", "config": {} }
      ],
      "transitions": [
          { "fromStepId": "step1", "toStepId": "step2" }
      ]
  }
  ```
- **Response**: `200 OK` with the registered definition.

### 2. Deprecate a Workflow
Mark a specific version as deprecated.
- **Endpoint**: `POST /api/workflows/{name}/versions/{version}/deprecate`
- **Response**: `200 OK`

## Executions

### 3. Start Execution
Trigger a new execution of the latest active version of a workflow.
- **Endpoint**: `POST /api/workflows/{workflowName}/executions`
- **Body** (Optional):
  ```json
  {
      "idempotencyKey": "unique-request-id"
  }
  ```
- **Response**: `200 OK`
  ```json
  {
      "executionId": "uuid...",
      "status": "CREATED",
      ...
  }
  ```

### 4. Get Execution Status
Get full details of an execution, including step history.
- **Endpoint**: `GET /api/executions/{executionId}`
- **Response**: `200 OK`
  ```json
  {
      "executionId": "uuid...",
      "status": "COMPLETED",
      "steps": [
          { "stepId": "step1", "status": "COMPLETED", ... }
      ]
  }
  ```

### 5. Control Execution
- **Pause**: `POST /api/executions/{executionId}/pause`
- **Resume**: `POST /api/executions/{executionId}/resume`
- **Cancel**: `POST /api/executions/{executionId}/cancel`

## Configuration & Observability

### 6. Get Worker Configuration
View current runtime settings.
- **Endpoint**: `GET /api/config`
- **Response**: `200 OK`
  ```json
  {
      "pollInterval": "PT0.1S",
      "lockDuration": "PT5M",
      "executionTimeout": "PT24H",
      "threads": 10
  }
  ```

### 7. Health Check
Simple ping endpoint.
- **Endpoint**: `GET /api/ping`
- **Response**: `pong`
