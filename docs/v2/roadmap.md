# V2 Roadmap: Platform Transformation

This document outlines the phased approach to transforming the workflow engine into a production-grade platform.

## 🧩 PHASE 1 — API Layer Foundation (Platform Entry Point)
**Objective**: Expose the engine through a clean REST API without corrupting core boundaries.

**Deliverables**:
- [ ] Spring Boot application module (`workflow-app`)
- [ ] API controller layer (`workflow-api`)
- [ ] DTO layer (separate from core models)
- [ ] Engine adapter service
- [ ] Basic health endpoint

**End State**:
- Start the app
- Register workflow
- Trigger execution
- Fetch execution status

**Constraints**:
- No authentication yet.
- No versioning yet.
- No UI yet.

## 🧩 PHASE 2 — Workflow Registry & Versioning
**Objective**: Introduce production-safe workflow lifecycle.

**Deliverables**:
- [ ] Persisted workflow definitions
- [ ] Workflow versioning model
- [ ] Execution tied to specific workflow version
- [ ] APIs to: List workflows, Fetch versions, Deprecate workflows

**Why**: Introduces backward compatibility and migration thinking.

## 🧩 PHASE 3 — Execution Query & Visibility Layer
**Objective**: Make the system explainable and inspectable.

**Deliverables**:
- [ ] Execution search API (by status, time range)
- [ ] Step-level history endpoint
- [ ] Failure inspection endpoint
- [ ] Structured response models

**End State**: Answer "What running?", "What failed?", "Why failed?".

## 🧩 PHASE 4 — Basic Security Layer
**Objective**: Introduce minimal multi-tenant awareness.

**Deliverables**:
- [ ] API Key authentication
- [ ] Request filter/interceptor
- [ ] Workflow ownership concept
- [ ] Restrict execution visibility per API key

**Constraints**: Keep it simple. No OAuth yet.

## 🧩 PHASE 5 — Deployment Readiness
**Objective**: Make the system production-packagable.

**Deliverables**:
- [ ] Dockerfile
- [ ] docker-compose with PostgreSQL
- [ ] Externalized configs
- [ ] Environment-based config profiles

**End State**: Run system with `docker-compose up`.

---

## 🧠 Architectural Guardrails
1. **Core module has zero Spring dependencies**.
2. **API layer never exposes core entities directly** (Use DTOs).
3. **All persistence remains behind interfaces**.
4. **No business logic inside controllers**.
5. **Adapter layer maps API ↔ core**.
