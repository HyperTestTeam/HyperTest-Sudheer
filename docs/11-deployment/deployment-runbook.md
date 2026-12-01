# Deployment runbook

This runbook is a checklist for the deployment owner. Hosting values and company deployment changes have not been verified or integrated. Do not execute production deployment or database actions from this document without explicit authorization.

## Before deployment

1. Confirm the approved source branch and integrate incoming `origin/main` changes. Review the company Dockerfile, environment template, production API URL, and CORS/security commits; do not replace them with local assumptions.
2. Confirm business approval for fees, membership/activation, required verification, password availability, personal-data handling, and any affiliate promotion/campaign copy.
3. Confirm the runtime and hosting design with the owner:
   - Frontend build from `frontend\`, output `dist`.
   - Java 21 backend, Maven Wrapper 3.10.1, Spring Boot 4.1.2.
   - Backend port binding, `/actuator/health`, Docker build context, Vercel SPA fallback, and Render service settings.
4. Review the exact MySQL target, backup, access, TLS, Flyway history/baseline, and migration order. V14 must precede V15. Do not use a populated unrelated schema, replay migrations, or enable Hibernate schema mutation.
5. Obtain secret values only through the approved hosting secret store. Verify variable names against [the handover inventory](ci-cd-handover.md); never paste values into this runbook or logs.
6. Confirm production profile settings, OTP delivery, Google OAuth callbacks, Razorpay webhook configuration, CORS origin, cookie security, and support/rollback ownership.
7. Build and validate in CI or an isolated pre-production environment. This documentation update did not run application tests.

## Deployment sequence

1. Capture the current deployed artifact identifiers and database backup/restore point using the approved platform procedure.
2. Deploy the reviewed backend artifact and apply only the approved ordered Flyway migrations through the application’s configured migration process.
3. Verify `/actuator/health` and expected application logs without exposing health details or secrets.
4. Deploy the frontend artifact and verify SPA deep-link fallback and the API base ending in `/api/v1`.
5. Run the smoke checks below with non-production test accounts/provider configuration. Do not trigger a real charge or send OTPs to unconsenting real users.
6. Record deployment version, migration versions, test evidence, approvals, and operator. Do not label the release production-ready until the owners’ gates pass.

## Smoke checks

- `GET /actuator/health` returns the expected healthy response without detailed component disclosure.
- Direct navigation and refresh work for `/`, `/register`, `/login`, `/welcome`, `/affiliate`, and enabled password routes.
- Frontend requests use the approved API origin and `/api/v1`; credentialed preflight and session-cookie behavior match the approved domain arrangement.
- Registration, OTP, Google, and password checks use isolated test accounts and approved test providers.
- Membership/payment status is read from the server. Do not use live payment credentials for a smoke test.
- Daily-promotion delivery is exercised with a test member and its date/claim behavior; the content remains demo data unless separately approved.
- Logs and responses contain no credentials, OTPs, full bank details, or unnecessary personal data.

## Rollback and recovery

- Application rollback: redeploy the last known-good frontend/backend artifact using the platform owner's documented procedure, then repeat health and smoke checks.
- Database rollback: do **not** manually reverse or replay Flyway migrations. V14/V15 are additive, but data and application compatibility must be assessed by the database owner. Prefer a reviewed forward-fix. Restore a backup only under the approved incident/recovery procedure.
- If login, CORS, or cookies fail, keep the deployment private, verify configured origins/profile/cookie attributes, and do not weaken security settings as a quick fix.
- If migration validation fails, stop rollout; preserve logs without secrets and escalate to the database owner. Do not alter existing records or baseline metadata to force success.
- If payment/provider behavior is uncertain, disable the affected feature through approved configuration and contact the provider/owner. Do not claim a charge or activation succeeded without server-side confirmation.

Actual Vercel/Render project IDs, domain names, rollback buttons, traffic strategy, and production contacts are **unverified** and must be added by the team leader after integration. See [CI/CD handover](ci-cd-handover.md), [known issues](../12-project-status/known-issues.md), and [security status](../../SECURITY.md).
