# UtsavSetu — Unified Event Marketplace & Management Platform

> Temporary configurable brand identity (`BRAND_NAME` / `NEXT_PUBLIC_BRAND_NAME`).

Enterprise modular-monolith EventTech platform built with **Java / Spring Boot 4.0 / Spring Modulith 2.0**, **PostgreSQL 16/18+** (with `btree_gist` exclusion constraints & Flyway migrations), and **Next.js 15 (App Router, TypeScript strict, Tailwind CSS, TanStack Query, React Hook Form + Zod)**.

All development, build, test, and startup workflows run **natively** using **PostgreSQL**, **Maven Wrapper (`mvnw` / `mvnw.cmd`)**, and **npm** — no Docker, Docker Compose, Kubernetes, or Terraform required. The application remains container-compatible for the future through environment-based configuration, externalised secrets, stateless runtime design, and standard startup commands.

## Prerequisites
- **Java JDK 21+ / 24 / 25 LTS** (bytecode target: Java 21 for broad local & LTS compatibility)
- **Node.js 22+ & npm**
- **PostgreSQL 16 or 18+** (with `uuid-ossp`, `pg_trgm`, and `btree_gist` extensions — all standard in PostgreSQL contrib/installer)

## Native Quick Start

### 1. Environment Configuration
```powershell
Copy-Item .env.example .env
```
Update `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and secrets as needed.

### 2. PostgreSQL Database
**Option A — Use your existing PostgreSQL server** (default port `5432`):
Create a database named `utsavsetu` and user `utsavsetu` matching `.env`.

**Option B — Isolated project-local PostgreSQL cluster** (port `5433`, leaves system PostgreSQL untouched):
```powershell
.\scripts\setup-local-db.ps1
```
Follow the printed `postgres.exe` and `CREATE DATABASE` commands once.

### 3. Run Backend & Frontend Natively
You can launch both servers with:
```powershell
.\scripts\start-dev.ps1
```
Or manually in two terminals:

```powershell
# Terminal 1 — Backend (Spring Boot 4.0 via Maven Wrapper)
cd backend
.\mvnw.cmd spring-boot:run

# Terminal 2 — Frontend (Next.js 15 via npm)
cd frontend
npm.cmd install
npm.cmd run dev
```

On macOS/Linux use `./mvnw spring-boot:run` and `npm run dev`.

### Endpoints (Single Unified Origin)
Next.js proxies API, Swagger, and Actuator routes straight to the Spring Boot backend (zero business logic duplicated):
- **App / All Portals**: http://localhost:3000
- **Backend API**: http://localhost:3000/api/v1
- **Swagger / OpenAPI**: http://localhost:3000/swagger-ui.html
- **Health**: http://localhost:3000/actuator/health

*(Spring Boot still listens internally on port `8080` and can also be called directly if needed.)*

## Native Testing & Builds
```powershell
.\scripts\run-tests.ps1
```
Or run individually:
```powershell
cd backend
.\mvnw.cmd -B test

cd ..\frontend
npm.cmd run typecheck
npm.cmd run build
```

## Demo Accounts (Seeded when `SEED_DEMO_DATA=true`)
| Portal | Email | Password |
|---|---|---|
| Customer | `customer@demo.utsavsetu.example` | `Demo@1234` |
| Vendor | `vendor@demo.utsavsetu.example` | `Demo@1234` |
| Event Planner | `planner@demo.utsavsetu.example` | `Demo@1234` |
| Admin | `admin@demo.utsavsetu.example` | `Admin@1234` |

## Documentation
- [ARCHITECTURE.md](docs/ARCHITECTURE.md)
- [DATABASE_ERD.md](docs/DATABASE_ERD.md)
- [STATE_MACHINES.md](docs/STATE_MACHINES.md)
- [SECURITY.md](docs/SECURITY.md)
- [PAYMENTS_SETTLEMENTS.md](docs/PAYMENTS_SETTLEMENTS.md)
- [COMPLIANCE_CHECKLIST.md](docs/COMPLIANCE_CHECKLIST.md)
- [MODULE_STATUS.md](docs/MODULE_STATUS.md)

## Future Optional Infrastructure
Docker/containerization, Redis distributed caching, managed cloud databases, and infrastructure-as-code are intentionally excluded from the current native workflow and remain optional future enhancements.
