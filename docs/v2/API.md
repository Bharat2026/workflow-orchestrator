# Workflow API Guide

## Base URL
`http://localhost:8080/api/workflows`

## Endpoints

### Start Workflow
**POST** `/start`

Request Body:
```json
{
  "workflowName": "payment-process",
  "input": {
    "amount": 100,
    "currency": "USD"
  }
}
```

Response:
```json
{
  "executionId": "550e8400-e29b-41d4-a716-446655440000",
  "status": "RUNNING",
  "startedAt": "2023-10-27T10:00:00Z"
}
```

### Get Execution Status
**GET** `/{executionId}`

Response:
```json
{
  "executionId": "550e8400-e29b-41d4-a716-446655440000",
  "workflowId": "payment-process",
  "status": "COMPLETED",
  "currentStepId": "step-3",
  "stepExecutions": [
    {
      "stepId": "step-1",
      "status": "COMPLETED",
      "output": { ... }
    }
  ]
}
```
