# Testing guide

## Frontend

From `frontend\`:

```powershell
npm ci
npm run lint
npm run build
```

There is no `npm test` script in the current package manifest. Do not treat a successful build as browser, PWA, accessibility, or production verification.

## Backend

From `backend\`:

```powershell
.\mvnw.cmd -version
.\mvnw.cmd test
```

For a focused test, use `.\mvnw.cmd "-Dtest=ActualTestClass" test` with the actual test class name. Inspect integration-test setup before running it: use only explicitly isolated fixtures and never the application or unrelated populated database. Tests requiring MySQL need an isolated MySQL instance/schema.

## Migration and flow testing

Validate Flyway migrations V1–V15 against an isolated representative schema. Exercise registration, verification, OTP/auth, password options, profile, membership/payment, and daily promotion flows with non-production test identities/provider modes. Never test live payments or send OTPs to unconsenting real users.

This documentation work did not execute builds or tests. Formal security review remains **NOT ASSESSED**. See [CI/CD handover](../11-deployment/ci-cd-handover.md) and [traceability](../03-architecture/feature-traceability.md).
