Tech Stack Finalization (v0)

This must satisfy ALL constraints from your first 4 prompts:

Free

Resume-safe

Interview-friendly

Solo-developer friendly

Production-realistic

✅ Backend Language
Java 17

Why this is the correct choice for you:

You already know it

Strong typing helps correctness

Excellent for state machines

Interviewers trust Java for backend systems

Works perfectly on Windows

This also aligns with:

“Big Tech mostly hires SWE, not framework specialists.”

✅ Backend Framework
Spring Boot (Minimal, Not Magic)

We will use:

Spring Web

Spring Data JPA

Spring Validation

We will avoid:

Reactive complexity

Too many starters

Opinionated abstractions

Interview framing:

“Spring Boot is used as an application container, not as a crutch.”

✅ Database
PostgreSQL (Primary)
H2 (Local Dev)

Why:

Relational → perfect for state machines

Free tier everywhere

Interview-standard

Easy local setup on Windows

JPA entities will map directly to our state tables.

✅ API Style
REST (JSON)

Reasons:

Simple

Debuggable

Interview-safe

UI-agnostic

GraphQL can come later if needed.

✅ Execution Runtime
Java Thread Pool (ExecutorService)

Why:

Explicit concurrency control

Easy retry handling

Easy to reason about

Evolves naturally to distributed workers

✅ Frontend (Phase 2)

Not now.

Later:

React + simple UI

Focus on observability, not beauty

Interviewers care more about:

Execution correctness

Logs

State visibility

✅ Deployment (v0)
Local:

Java app

H2 / Postgres

Run from IntelliJ / VS Code

Cloud (Free):

Render / Railway / Fly.io

Docker-based

Free PostgreSQL

We’ll do this after core engine works.

3️⃣ Folder Structure (Before Coding)

Create this now:

workflow-orchestrator/
├── docs/
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com.workflow.orchestrator/
│   │   │       ├── api/
│   │   │       ├── engine/
│   │   │       ├── executor/
│   │   │       ├── persistence/
│   │   │       ├── model/
│   │   │       └── OrchestratorApplication.java
│   │   └── resources/
│   │       └── application.yml
│   └── test/
├── pom.xml
└── README.md


This structure itself is interview-grade.

4️⃣ What We Build First (Important)

We do NOT start with UI or APIs.

Correct order:

Step 1: Core Models

Workflow

Execution

NodeExecution

Enums (states)

Step 2: Persistence Layer

JPA entities

Repositories

Step 3: Execution Engine

Engine loop

NodeExecutor interface

One simple node type

Step 4: API (Thin Layer)

Trigger execution

Check status