# Local developer setup

This guide covers a local development start. It does not configure production or authorize using a shared database.

## Prerequisites

- Git.
- Node.js 22.13+ and npm (current project setup baseline; the manifest does not pin a Node engine).
- Java 21 (Maven Wrapper distribution is 3.10.1).
- MySQL for backend workflows; use a dedicated local/test schema and never point tests at a shared or production database.

## Frontend

From `frontend\`:

```powershell
npm ci
npm run lint
npm run dev
```

Vite serves locally at `http://localhost:5173`. The Axios client defaults to `http://localhost:8080/api/v1`; an override can be set with `VITE_API_BASE_URL` in an ignored local Vite environment file such as `.env.local`. Keep actual environment files untracked. Use `.env.example` only as the safe variable-name/configuration reference; it does not replace checking the target API and provider settings.

For a production bundle, run `npm run build`; output is `dist\`.

## Backend

Set `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` for a dedicated local MySQL schema. Verify the JDBC target carefully; this guide does not access or modify any database. Run from `backend\`:

```powershell
.\mvnw.cmd -version
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run
```

The default server port is 8080 (`SERVER_PORT` can override). Health endpoint: `http://localhost:8080/actuator/health`. Flyway runs ordered migrations (current V1–V15); never enable Hibernate schema mutation or replay/edit applied migrations.

## Validation and support

Frontend has lint/build scripts but no `npm test` script. Backend tests requiring MySQL need an explicitly isolated fixture. See [testing guide](../10-testing/testing-guide.md), [environment variables](environment-variables.md), and [troubleshooting](troubleshooting.md).
