# V2 Workflow Orchestrator

## Overview
The V2 Workflow Orchestrator is a modular, hexagonal platform designed for executing durable workflows.
It separates core logic from runtime execution and infrastructure concerns.

## Key Features
- **Hexagonal Architecture**: Core domain logic is isolated from external dependencies.
- **Durable Execution**: Workflows state is persisted at every step.
- **Retry Mechanism**: Built-in exponential backoff for transient failures.
- **Modular Design**:
  - `workflow-engine`: Pure Java core (no Spring/DB).
  - `workflow-runtime`: Execution management and persistence abstraction.
  - `workflow-api`: REST API layer.
  - `workflow-app`: Spring Boot bootstrap application.

## Getting Started
See [ARCHITECTURE.md](./ARCHITECTURE.md) for design details.
See [API.md](./API.md) for REST API usage.
