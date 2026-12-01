# ZayloPe

ZayloPe is a React/Vite web application with a Java/Spring Boot API and MySQL persistence. The current source includes applicant registration and contact verification, OTP and Google authentication, optional password credentials and recovery, payment and membership flows, applicant profile endpoints, and an affiliate workspace. Some affiliate content is demonstration data. Source presence does not establish business approval, successful deployment, or production readiness.

## Project status

- Membership price, program terms, approval rules, payout policy, and the intended relationship with Zaylo commerce are **Pending Management Confirmation**. See [pending decisions](docs/02-requirements/pending-business-decisions.md).
- The affiliate workspace includes sample products, campaigns, and metrics. Real catalog, attribution, commissions, balances, and payouts require approved backend services.
- Password creation, login, and recovery are controlled by configuration. Google OAuth and OTP delivery also require environment configuration.
- Formal security review is **NOT ASSESSED**. See [SECURITY.md](SECURITY.md).
- The current integration branch still has incoming changes on `origin/main`, including deployment work. See the [CI/CD handover](docs/11-deployment/ci-cd-handover.md).

## Technology

| Area | Source-declared technology |
|---|---|
| Frontend | React 19.3.1, Vite 8.3.6, React Router 7.18.5, Axios |
| Frontend checks | oxlint 1.90.0; reusable Node/Playwright checks under `frontend/qa/` |
| Backend | Java 21, Spring Boot 4.1.2, Maven Wrapper |
| Persistence | MySQL, Spring Data JPA, Flyway |
| Payment/PDF | Razorpay integration; client-side receipt PDF generation; Apache PDFBox dependency |

`package.json` does not pin a Node engine. The current setup guide uses Node.js 22.13+ as the development baseline; confirm the CI runtime with the deployment owner.

## Repository layout

- `frontend/` — SPA, public assets, and reusable QA source.
- `backend/` — API, properties, Flyway migrations, Maven wrapper, and tests.
- `docs/01-project/` through `docs/12-project-status/` — numbered product, architecture, reference, development, deployment, and status documentation.
- `docs/phase-1/` — retained historical requirements/design material; unresolved decisions remain pending, not approved by implementation.

The backend's Maven wrapper is pinned to Maven 3.10.1. Do not commit generated `frontend/dist/`, `backend/target/`, dependency directories, local `.env` files, screenshots, traces, or database exports.

## Local setup

Follow [the complete developer setup guide](docs/09-development/local-setup.md). It requires Java 21, Node.js/npm, and a dedicated isolated MySQL schema. Do not point tests at a populated application database.

Quick commands from the repository root:

```powershell
Set-Location .\frontend
npm ci
npm run lint
npm run build
```

```powershell
Set-Location ..\backend
.\mvnw.cmd test
.\mvnw.cmd package
```

MySQL-backed tests must use an explicitly isolated test database. The commands above were not executed as part of this documentation update.

## Documentation and contribution

- Start at [docs/README.md](docs/README.md).
- Read [CONTRIBUTING.md](CONTRIBUTING.md) before changing code or documentation.
- See [CHANGELOG.md](CHANGELOG.md) for the current uncommitted documentation work and [SECURITY.md](SECURITY.md) for security reporting guidance.

## Deployment

The backend exposes `/actuator/health` and defaults to port 8080. The frontend build output is `frontend/dist/`. The current local branch has no verified Vercel/Render manifests, Dockerfile, or CI workflow. Hosting values, Docker build context, CORS origins, cookie behavior, smoke tests, and rollback steps require owner confirmation; see the [deployment runbook](docs/11-deployment/deployment-runbook.md).
