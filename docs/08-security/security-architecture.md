# Security architecture notes

**Formal security review: NOT ASSESSED.** This document records selected source/configuration facts and deployment checks; it is not security clearance. The optional CSO review workflow was blocked because its trusted launcher was unavailable. Do not bypass it or claim a completed formal audit.

## Source-observable controls

- Applicant authentication includes OTP, Google OAuth, optional password flows and server-managed HTTP-only sessions.
- Password recovery uses an HTTP-only `SameSite=Strict` cookie with a five-minute lifetime.
- CORS is configured through `APP_CORS_ALLOWED_ORIGIN`; frontend requests include credentials and the `X-Zaylope-Request` header.
- Flyway manages schema changes; Hibernate schema mutation is disabled.
- Application properties include settings for OTP, password controls, document uploads/retention, bank encryption, payment provider, and session behavior.

These are not proof of correct production configuration or resistance to attack. Current local applicant/onboarding cookies use `SameSite=Lax`; password-reset authorization uses `SameSite=Strict`. Unrelated frontend/backend sites may prevent those cookies from accompanying API calls. Verify the approved domain arrangement, cookie `Secure`/`SameSite` settings, CORS allowlists, secret storage/rotation, authentication abuse controls, sensitive-data authorization and retention, and webhook validation.

## Required owners and validation

Use the approved security review process after trusted tooling is restored. The deployment owner must provide environment-specific settings without exposing values. Database and product owners must approve data collection, retention, recovery and payment behavior. See [SECURITY.md](../../SECURITY.md), [data protection](data-protection.md), and [handover](../11-deployment/ci-cd-handover.md).
