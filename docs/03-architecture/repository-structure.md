# Repository structure

| Path | Purpose |
|---|---|
| `frontend/` | React/Vite SPA, reusable assets and frontend package manifests. |
| `backend/` | Spring Boot application, Maven wrapper, resources, tests and Flyway migrations. |
| `docs/` | Numbered project, requirements, architecture, module, database, API, UX, security, development, testing, deployment and status documentation. |
| `README.md`, `PRODUCT.md`, `DESIGN.md` | Repository entry point, product scope and interface guidance. |
| `CONTRIBUTING.md`, `SECURITY.md`, `CHANGELOG.md` | Contribution expectations, security reporting/status, and source change history. |

Generated reports, local screenshots, preview artifacts, dependencies and build outputs are not canonical documentation or application source. Consult `.gitignore` and review each artifact's purpose before staging. The root architecture JSON reports are assessment artifacts, not runtime inputs. Historical Phase 1 documents remain retained.

Hosting configuration and Docker build context need reconciliation with incoming company changes before deployment. See [handover](../11-deployment/ci-cd-handover.md).
