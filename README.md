# LegacyBridge AI

LegacyBridge AI is a source-only repository for COBOL analysis and modernization.

## What it contains

- `backend/` — Java Spring Boot backend
- `frontend/` — Angular frontend

## Prerequisites

- Java 17
- Maven
- Node.js 18+ and npm

## Backend

```powershell
cd backend
mvn clean package
mvn spring-boot:run
```

## Frontend

```powershell
cd frontend
npm install
npm start
```

## Notes
- Get your gemini key generated from google ai studio (aistudio.google.com) and paste it in api keys in application properties file.
- Do not commit `backend/target`, `frontend/node_modules`, `frontend/.angular`, or `infra/`.
- This repo is source-only; it does not include JDK, Node, or PostgreSQL binaries.
