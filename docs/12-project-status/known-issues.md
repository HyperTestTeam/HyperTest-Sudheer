# Known issues and open verification

These are known documentation/release blockers, not proof of defects in every environment.

1. **Remote integration pending:** company changes for Dockerfile, environment template, production API URL, CORS and request security are not integrated on the local branch.
2. **Hosting settings unverified:** Vercel/Render project, domains, Docker context, port binding, SPA fallback, health check, secret mapping, and rollback controls require owner confirmation.
3. **Credentialed cross-origin behavior:** verify CORS origin, custom request header and cookie `Secure`/`SameSite` compatibility in the actual deployment.
4. **Database rollout:** validate Flyway V1–V15 against an isolated representative schema; obtain database backup and migration approval before production.
5. **Product policy:** membership, pricing, verification, affiliate earnings, promotion rewards, data collection and retention decisions remain pending management confirmation.
6. **Formal security review:** **NOT ASSESSED** because the approved CSO launcher was unavailable. Do not bypass its requirements or claim clearance.
7. **Application validation:** no builds, tests, browser checks, or production checks were run for this documentation-only task.

See [deployment handover](../11-deployment/ci-cd-handover.md), [pending decisions](../02-requirements/pending-business-decisions.md), and [SECURITY.md](../../SECURITY.md).
