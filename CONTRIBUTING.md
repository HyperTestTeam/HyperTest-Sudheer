# Contributing

This repository is on an integration branch with company changes still pending. Follow the approved branch and review process; do not assume that pushing directly to `main` is authorized. See [the CI/CD handover](docs/11-deployment/ci-cd-handover.md) for what remains unverified.

## Before changing code

1. Read [the developer setup guide](docs/09-development/local-setup.md), [coding standards](docs/09-development/coding-standards.md), and the relevant feature documentation.
2. Check `git status --short` and preserve unrelated local changes.
3. Keep secrets, personal data, generated output, screenshots, traces, and local database exports out of commits.
4. For business behavior, check [pending decisions](docs/02-requirements/pending-business-decisions.md); source behavior is not management approval.

## Frontend

From `frontend\`, install the lockfile dependencies and run the existing scripts:

```powershell
npm ci
npm run lint
npm run build
```

There is no `npm test` script. Reusable QA source is under `frontend/qa/`; inspect each script's prerequisites and fixtures before running it.

## Backend

Use Java 21 and the checked-in Maven Wrapper (distribution 3.10.1). From `backend\`:

```powershell
.\mvnw.cmd -version
.\mvnw.cmd "-Dtest=ActualTestClass" test
.\mvnw.cmd test
.\mvnw.cmd package
```

MySQL-backed tests must use an explicitly isolated test schema/server. Do not run them against a shared or populated application database. Do not change `ddl-auto`, replay migrations, or modify records to make tests pass.

## Database changes

- Add forward-only Flyway migrations; inspect the full existing migration history first.
- The current source has migrations through V15. V14 precedes V15 and `spring.flyway.out-of-order=false`.
- Review schema compatibility, rollback/forward-recovery, and deployment sequencing with the database owner before rollout.
- Do not access or modify production data as part of local validation.

## Documentation

Keep the numbered `docs/01-project/` through `docs/12-project-status/` structure. Add source links, distinguish implementation from policy, and label unverified hosting/security behavior. Validate relative links and run `git diff --check`.
