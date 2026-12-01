# CI/CD and deployment handover

This is a source-based handover, not a pipeline or hosting configuration. **Do not implement workflows from this document without the deployment owner's review.** Current local branch has no verified Dockerfile, Vercel/Render manifest, or GitHub Actions workflow. The repository now includes source-level defaults for the supplied production API and CORS origin, but platform settings, secret values, and any incoming company deployment commits still require owner reconciliation.

## Build and test units

| Unit | Working directory | Source-supported commands | Artifact |
|---|---|---|---|
| Frontend | `frontend\` | `npm ci`; `npm run lint`; `npm run build` | `frontend\dist\` |
| Backend | `backend\` | `.\mvnw.cmd -version`; `.\mvnw.cmd test`; `.\mvnw.cmd package` | Spring Boot JAR under `backend\target\` |

Java is 21; Maven Wrapper distribution is 3.10.1; Spring Boot is 4.1.2. The current setup baseline is Node.js 22.13+ and npm, but `package.json` does not pin a Node engine. Confirm the CI Node version with the team leader. Frontend has no `npm test` script. MySQL-backed tests must use an explicitly isolated MySQL instance/schema; do not make a pipeline point at a shared application database.

## Runtime and data

- Backend defaults to port `8080` through `SERVER_PORT`; Vite development server defaults to `5173`.
- Health endpoint: `GET /actuator/health`. Health details/components are configured not to be exposed.
- Base Spring profile defaults to `dev`; the checked-in `prod`/`production` property files default email/mobile OTP flags to disabled and the secure-cookie setting to enabled. Confirm the exact `SPRING_PROFILES_ACTIVE` value and deployed profile file, and explicitly verify OTP flags and `APPLICANT_SESSION_SECURE_COOKIE` in the host.
- MySQL and Flyway are enabled. `spring.jpa.hibernate.ddl-auto=none`; Flyway validates on migrate, baseline version is 9, and out-of-order migrations are disabled.
- Migrations are V1–V15. V14 creates `affiliate_popup_daily`; V15 creates `applicant_password_credentials` and `applicant_security_events`. Preserve V14-before-V15 order.
- Build output directories (`frontend\dist\`, `backend\target\`) are deployment artifacts and are not source files.

## Environment variable names

Names below come from the current application properties and frontend example. This list contains **no secret values**. Decide which are required for each deployed feature/profile; never commit their values.

**Frontend** (`frontend/.env.example`): `VITE_API_BASE_URL`, `VITE_GOOGLE_CLIENT_ID`, `VITE_ENABLE_PASSWORD_CREATION`, `VITE_ENABLE_PASSWORD_LOGIN`, `VITE_ENABLE_PASSWORD_RECOVERY`, `VITE_PASSWORD_MIN_LENGTH`, `VITE_ZAYLO_SHOP_URL`, `VITE_ZAYLO_STORE_DOMAINS`.

For the supplied Vercel project, configure `VITE_API_BASE_URL=https://hypertest-sudheer-1.onrender.com/api/v1`. If Google sign-in is enabled, configure its public `VITE_GOOGLE_CLIENT_ID` to match Render's `GOOGLE_CLIENT_ID`. Do not put database, SMTP, Google client secrets, JWT/session keys, payment credentials, or other backend secrets in Vercel variables.

**Backend core/session/database:** `SPRING_PROFILES_ACTIVE`, `SERVER_PORT`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_POOL_MAX_SIZE`, `DB_POOL_MIN_IDLE`, `APP_CORS_ALLOWED_ORIGIN`, `APPLICANT_SESSION_SECURE_COOKIE`, `SESSION_SECURE_COOKIE`, `APPLICANT_ONBOARDING_LIFETIME`, `PENDING_RESERVATION_TTL`.

For Render, set `SPRING_PROFILES_ACTIVE=prod`, `APP_CORS_ALLOWED_ORIGIN=https://hyper-test-sudheer.vercel.app`, and `APPLICANT_SESSION_SECURE_COOKIE=true`. Supply the database values through Render's secret environment. Confirm Render's assigned listening port against `SERVER_PORT` (the source default is `8080`).

**OTP/email/Google:** `OTP_HASH_KEY`, `EMAIL_OTP_ENABLED`, `MOBILE_OTP_ENABLED`, `OTP_MOCK_DELIVERY`, `OTP_MOCK_CONSOLE_ENABLED`, `OTP_MOCK_LOCAL_APPLICATION`, `OTP_MOCK_SYNTHETIC_ACCOUNTS`, `SMTP_FROM`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_HEALTH_ENABLED`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`.

For Render email OTP, enable `EMAIL_OTP_ENABLED=true`, keep `OTP_MOCK_DELIVERY=false` and `OTP_MOCK_CONSOLE_ENABLED=false`, and configure the required `SMTP_*` values and `OTP_HASH_KEY` as backend-only settings. The current Google credential-token verifier reads `GOOGLE_CLIENT_ID`; `GOOGLE_CLIENT_SECRET` is not used by that flow.

**Password/payment/bank:** `PASSWORD_CREATION_ENABLED`, `PASSWORD_LOGIN_ENABLED`, `PASSWORD_RECOVERY_ENABLED`, `PASSWORD_MIN_LENGTH`, `PASSWORD_LOGIN_ACCOUNT_LIMIT`, `PASSWORD_LOGIN_BASE_COOLDOWN`, `PASSWORD_LOGIN_DIAGNOSTICS_ENABLED`, `PASSWORD_LOGIN_IDENTIFIER_LIMIT`, `PASSWORD_LOGIN_IP_LIMIT`, `PASSWORD_LOGIN_MAX_COOLDOWN`, `PASSWORD_LOGIN_WINDOW`, `PASSWORD_SHORT_STANDALONE_APPROVED`, `RAZORPAY_AMOUNT_PAISE`, `RAZORPAY_API_URL`, `RAZORPAY_CURRENCY`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_MOCK_GATEWAY`, `RAZORPAY_WEBHOOK_SECRET`, `BANK_ENCRYPTION_KEY`.

**Document policy/storage:** `DOCUMENT_AUTHORIZED_PERSONNEL`, `DOCUMENT_COLLECTION_PURPOSE`, `DOCUMENT_DELETION_POLICY`, `DOCUMENT_OPTIONAL_TYPES`, `DOCUMENT_PRIVACY_NOTICE`, `DOCUMENT_PRIVACY_NOTICE_VERSION`, `DOCUMENT_REQUIRED_TYPES`, `DOCUMENT_RETENTION_CRON`, `DOCUMENT_RETENTION_PERIOD`, `DOCUMENT_RETENTION_POLICY`, `DOCUMENT_STORAGE_DIRECTORY`, `DOCUMENT_UPLOADS_ENABLED`.

Not every variable is appropriate for every profile. Production owners must confirm required/optional status, provider setup, rotation/backup ownership, and whether the feature should be enabled. Do not infer safety from a local default.

## Hosting requirements to confirm

### Frontend / Vercel

Source-compatible build settings are root directory `frontend`, install `npm ci`, build `npm run build`, output `dist`. Configure an SPA fallback for deep routes such as `/register`, `/login`, `/affiliate/*`, and `/reset-password`. No current Vercel manifest or production project settings were verified.

### Backend / Render

The backend runs as a Spring Boot application and listens on `SERVER_PORT` (default 8080). Render's service type, root directory, Docker build context, health-check configuration, runtime environment, and mapping from any platform-provided port to `SERVER_PORT` are unverified. Inspect the incoming company Dockerfile and Render configuration after integration; do not guess the build context.

## CORS and cookies

`frontend/src/Services/api.js` uses `withCredentials: true`, includes `/api/v1` in its configured base URL, normalizes trailing slashes, and sends `X-Zaylope-Request`. API endpoint paths omit the `/api/v1` prefix. The backend exposes `APP_CORS_ALLOWED_ORIGIN`. Applicant and onboarding cookies are named `ZAYLOPE_APPLICANT` and `ZAYLOPE_ONBOARDING`, are HTTP-only, use `SameSite=Lax` in current source, and have source defaults of 30 and 15 minutes respectively. Secure-cookie behavior is configuration-driven. Password reset uses the HTTP-only `ZAYLOPE_PASSWORD_RESET` cookie, `SameSite=Strict`, and a five-minute lifetime.

The supplied Vercel and Render hostnames are different sites. A live credentialed preflight from the supplied Vercel origin to Render returned HTTP 403 before the new profile configuration; retest after setting the Render variables and deploying. Even with successful CORS, Lax/Strict cookies may not be sent on cross-site API requests. Confirm the final domain arrangement and authentication flows in a real browser. Do not weaken cookie policy without security review; same-site custom domains are the recommended path.

Before selecting separate Vercel/Render domains, verify allowed-origin configuration, credentialed preflight behavior, cookie `Secure`/`SameSite` rules, and the custom request header in a real deployment. Cross-site cookie behavior is a compatibility risk; this documentation does not assert it works.

## Minimum pipeline gates (proposal for owner)

1. Install locked frontend dependencies; lint and build.
2. Use Java 21 and the checked-in wrapper; run backend tests with isolated MySQL fixtures where needed; package.
3. Validate Flyway against an isolated, representative schema; do not run migrations against production from an unreviewed pipeline.
4. Publish versioned `frontend/dist` and backend JAR/image artifacts; retain the last known-good versions.
5. Smoke-test `/actuator/health`, frontend deep routes, API prefix, CORS/session behavior, and approved non-live authentication flow.
6. Require explicit human approval for production deployment and database migration.

No CI/CD pipeline was created or changed by this documentation work. See the [deployment runbook](deployment-runbook.md).
