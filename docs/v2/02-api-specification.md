# V2 API Specification: Core Workflow Platform

## Overview
This document defines the REST API surface for the V2 Platform.
These endpoints expose the V1 capabilities for managing and executing workflows.

## Base URL
`/api/v1`

## Endpoints

### 1. Workflow Definitions
Manage available workflow blueprints.

-   `GET /workflows`
    -   **Purpose**: List all registered workflow definitions.
    -   **Response**: `200 OK` (List of `WorkflowDefinitionResponse`)

-   `GET /workflows/{workflowId}`
    -   **Purpose**: Get details of a specific workflow definition.
    -   **Response**: `200 OK` (Single `WorkflowDefinitionResponse`)

### 2. Workflow Executions
Manage running instances of workflows.

-   `POST /executions`
    -   **Purpose**: Start a new workflow execution.
    -   **Request Body**:
        ```json
        {
          "workflowId": "order-process",
          "context": { ... } // Optional initial data
        }
        ```
    -   **Response**: `201 Created` (Returns `WorkflowExecutionResponse`)

-   `GET /executions/{executionId}`
    -   **Purpose**: Get the current status of an execution.
    -   **Response**: `200 OK` (Returns `WorkflowExecutionResponse` with steps and status)

-   `POST /executions/{executionId}/resume`
    -   **Purpose**: Manually resume a failed or paused workflow.
    -   **Response**: `200 OK` (Returns updated status)

-   `GET /executions` (Optional V2.1)
    -   **Purpose**: Query execution history (filter by status, date).
    -   **Response**: `200 OK` (List of `WorkflowExecutionResponse`)

## Data Models (DTOs)

### WorkflowExecutionResponse
```json
{
  "executionId": "uuid",
  "workflowId": "order-process",
  "status": "RUNNING",
  "currentStepId": "step-2",
  "startedAt": "2024-01-01T10:00:00Z",
  "steps": [
    {
      "stepId": "step-1",
      "status": "COMPLETED",
      "startedAt": "..."
    }
  ]
}
```

## Error Handling
-   `400 Bad Request`: Validation failures (e.g., missing workflowId).
-   `404 Not Found`: Execution or Definition not found.
-   `500 Internal Server Error`: Unexpected engine failures.
