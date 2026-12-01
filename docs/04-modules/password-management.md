# Password management

Password creation, login, reset, and change are implemented in source and are configuration-gated. This is not a recommendation to enable them in production.

## API reference

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/applicants/me/password/status` | Read authenticated account password status. |
| `POST` | `/api/v1/applicants/me/password` | Create the applicant password. |
| `POST` | `/api/v1/auth/password/login` | Authenticate using password. |
| `POST` | `/api/v1/auth/password/reset/request` | Start password recovery. |
| `POST` | `/api/v1/auth/password/reset/verify` | Verify recovery challenge and issue short-lived reset authorization. |
| `GET` | `/api/v1/auth/password/reset/status` | Read reset authorization state. |
| `POST` | `/api/v1/auth/password/reset/confirm` | Set the reset password and clear prior sessions. |
| `POST` | `/api/v1/applicants/me/password/change` | Change password for an authenticated applicant. |

The password reset authorization uses an HTTP-only `ZAYLOPE_PASSWORD_RESET` cookie scoped to the reset path, with `SameSite=Strict`, secure-cookie behavior from session configuration, and a five-minute lifetime. Successful password change clears applicant, onboarding, and reset cookies. Do not expose password values in logs or documentation.

## Configuration

Backend feature names include `PASSWORD_CREATION_ENABLED`, `PASSWORD_LOGIN_ENABLED`, `PASSWORD_RECOVERY_ENABLED`, `PASSWORD_MIN_LENGTH`, the `PASSWORD_LOGIN_*` throttle/diagnostics settings, and `PASSWORD_SHORT_STANDALONE_APPROVED`. Frontend flags are `VITE_ENABLE_PASSWORD_CREATION`, `VITE_ENABLE_PASSWORD_LOGIN`, `VITE_ENABLE_PASSWORD_RECOVERY`, and `VITE_PASSWORD_MIN_LENGTH`. The server is authoritative; keep frontend/backend policy aligned.

In development, frontend flag helpers may enable features unless explicitly set to `false`; the committed frontend example sets the flags to `false`. Production must use explicit owner-approved values. See [environment variables](../09-development/environment-variables.md).

## Persistence

V15 adds `applicant_password_credentials` (unique applicant owner, hash, created/updated timestamps, credential version) and `applicant_security_events` (event id, applicant, type, timestamp and owner/time index). It references the existing `applicants` table and is additive. V14 precedes V15; review the target Flyway history and backup/forward-recovery plan before rollout.

## Validation and limitations

Relevant source includes `credentials/`, `ApplicantAuthChallengeService`, `ApplicantSessionFilter`, and `ApplicantSessionService`. Unit and MySQL/HTTP test source exists under `backend/src/test/java/com/zaylope/registration/credentials/`; tests were not run for this documentation change. Do not infer breach-check coverage or production safety solely from class names. See [feature traceability](../03-architecture/feature-traceability.md) and [security status](../../SECURITY.md).
