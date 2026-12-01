# ZayloPe documentation

This index separates approved business decisions from behavior present in source. Implementation does not approve policy, prove production behavior, or constitute security clearance. Current formal security status: **NOT ASSESSED**; see [SECURITY.md](../SECURITY.md).

## Numbered documentation

| Section | Contents |
|---|---|
| [01 — Project](01-project/project-overview.md) | [Business model](01-project/business-model.md), [glossary](01-project/glossary.md), overview, scope |
| [02 — Requirements](02-requirements/business-requirements.md) | Business and technical requirements; [pending business decisions](02-requirements/pending-business-decisions.md) |
| [03 — Architecture](03-architecture/system-architecture.md) | System, frontend, backend, repository structure, [feature traceability](03-architecture/feature-traceability.md) |
| [04 — Modules](04-modules/registration.md) | Registration, OTP, authentication, [password management](04-modules/password-management.md), [applicant profile](04-modules/applicant-profile.md), [daily promotions](04-modules/daily-promotions.md), payment, and secondary modules |
| [05 — Database](05-database/database-design.md) | Schema, [data dictionary](05-database/data-dictionary.md), and migration history |
| [06 — API](06-api/api-reference.md) | Current controller routes and [error codes](06-api/error-codes.md) |
| [07 — Design](07-design/design-system.md) | Design tokens and UX boundaries |
| [08 — Security](08-security/security-architecture.md) | Security architecture and data-protection notes; not a clearance |
| [09 — Development](09-development/local-setup.md) | Complete setup, [environment variable names](09-development/environment-variables.md), standards, troubleshooting |
| [10 — Testing](10-testing/testing-guide.md) | Test commands, limitations, and acceptance criteria |
| [11 — Deployment](11-deployment/deployment-guide.md) | [CI/CD handover](11-deployment/ci-cd-handover.md), [deployment runbook](11-deployment/deployment-runbook.md), production checklist |
| [12 — Project status](12-project-status/implementation-status.md) | Implementation status, known issues, roadmap |

## Reading paths

- **New developer:** [local setup](09-development/local-setup.md) → [repository structure](03-architecture/repository-structure.md) → [system architecture](03-architecture/system-architecture.md) → [contributing](../CONTRIBUTING.md).
- **Product/management:** [project overview](01-project/project-overview.md) → [pending decisions](02-requirements/pending-business-decisions.md) → [implementation status](12-project-status/implementation-status.md).
- **API/database developer:** [API reference](06-api/api-reference.md) → [database design](05-database/database-design.md) → [migrations](05-database/database-migrations.md).
- **QA:** [testing guide](10-testing/testing-guide.md) → [acceptance criteria](10-testing/acceptance-criteria.md) → [known issues](12-project-status/known-issues.md).
- **Deployment owner:** [CI/CD handover](11-deployment/ci-cd-handover.md) → [deployment runbook](11-deployment/deployment-runbook.md) → [environment variables](09-development/environment-variables.md).

## Authority and history

For implemented API behavior, use the backend controllers and tests; for schema, use the ordered Flyway files under `backend/src/main/resources/db/migration/`. Business policy remains pending where identified in the decision register. The numbered 01–12 set is the current documentation structure; parallel legacy folders such as `api/`, `database/`, `deployment/`, `design/`, `requirements/`, and `testing/` are retained but are not the canonical current references. Historical files under [`phase-1/`](phase-1/) are retained as historical inputs and must not be interpreted as current approval.

Generated and working artifacts under `audits/`, `previews/`, and `architecture/` are not authoritative product or deployment documentation. Review each artifact's purpose, data sensitivity, and reproducibility before any separate repository-hygiene decision; this documentation task did not delete or relocate them. Deployment changes on the incoming company branch have not yet been integrated; production hosting details remain unverified.

Top-level references: [README](../README.md), [PRODUCT](../PRODUCT.md), [DESIGN](../DESIGN.md), [CHANGELOG](../CHANGELOG.md), [SECURITY](../SECURITY.md), and [CONTRIBUTING](../CONTRIBUTING.md).
