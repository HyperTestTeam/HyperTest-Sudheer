# Production readiness checklist

This checklist is not a production-readiness declaration. Hosting configuration, incoming company changes, production settings, formal security review, and runtime validation remain outstanding.

- [ ] Integrate and review company Dockerfile, environment, production API URL, CORS and security changes.
- [ ] Confirm Java/Node versions, build contexts, Vercel SPA fallback, Render port binding and health-check settings.
- [ ] Confirm production environment variable names, requiredness, secret-store ownership and rotation.
- [ ] Verify approved CORS origin, credentialed requests, `X-Zaylope-Request`, cookie domain/Secure/SameSite settings.
- [ ] Confirm MySQL target, backup, Flyway V1–V15 ordering, migration rehearsal and recovery owner.
- [ ] Confirm OTP, Google OAuth, SMTP and Razorpay providers, test/live modes and callback/webhook configuration.
- [ ] Obtain management approval for membership/payment terms, applicant verification, referral, promotion, privacy and retention rules.
- [ ] Complete formal security review through the trusted approved process; current status is **NOT ASSESSED**.
- [ ] Run frontend lint/build, backend tests, isolated database/migration validation and approved smoke tests.
- [ ] Record artifact identifiers, approvals, migration version, rollback plan, monitoring and incident contacts.

See [CI/CD handover](ci-cd-handover.md) and [deployment runbook](deployment-runbook.md). Do not deploy until the responsible owners complete applicable items.
