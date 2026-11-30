# Known issues and open verification

These are known documentation/release blockers, not proof of defects in every environment.

1. **Remote integration pending:** Dockerfile, environment template, production API URL and CORS/request security changes are prepared locally; deployment verification remains pending.
2. **Hosting settings unverified:** Vercel/Render project, domains, Docker context, port binding, SPA fallback, health check, secret mapping, and rollback controls require owner confirmation.
3. **Credentialed cross-origin behavior:** verify CORS origin, custom request header and cookie `Secure`/`SameSite` compatibility in the actual deployment.
4. **SMTP deployment configuration:** Render SMTP host, port, credentials, sender address and `EMAIL_OTP_ENABLED` remain owner-provided deployment secrets and are not verified in source.
5. **Database rollout:** validate Flyway V1–V15 against an isolated representative schema; obtain database backup and migration approval before production.
6. **Product policy:** membership, pricing, verification, affiliate earnings, promotion rewards, data collection and retention decisions remain pending management confirmation.
7. **Formal security review:** **NOT ASSESSED** because the approved CSO launcher was unavailable. Do not bypass its requirements or claim clearance.
8. **Application validation:** no builds, tests, browser checks, or production checks were run for this documentation-only task.

See [deployment handover](../11-deployment/ci-cd-handover.md), [pending decisions](../02-requirements/pending-business-decisions.md), and [SECURITY.md](../../SECURITY.md).
