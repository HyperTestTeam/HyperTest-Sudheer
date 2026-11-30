# Deployment guide

Use the source-verified [CI/CD handover](ci-cd-handover.md) and owner-operated [deployment runbook](deployment-runbook.md) as the current guidance. This page intentionally does not prescribe unverified host settings.

Source facts: frontend builds from `frontend\` to `dist\`; backend is Java 21/Spring Boot 4.1.2 with Maven Wrapper 3.10.1; backend defaults to port 8080 and exposes `/actuator/health`; MySQL schema is managed by Flyway V1–V15. Environment and hosting configuration are detailed in the handover.

## Supplied production endpoints

The requested frontend origin is `https://hyper-test-sudheer.vercel.app`; the requested backend origin is `https://hypertest-sudheer-1.onrender.com`. Platform project settings and remote environment values are not accessible from this repository, and no deployment was performed.

Set `VITE_API_BASE_URL=https://hypertest-sudheer-1.onrender.com/api/v1` in Vercel. The local `.env.example` value remains `http://localhost:8080/api/v1`; the production build fallback uses the supplied Render API URL, and the API client removes trailing slashes. API call sites use paths without another `/api/v1` prefix.

Set `SPRING_PROFILES_ACTIVE=prod` and `APP_CORS_ALLOWED_ORIGIN=https://hyper-test-sudheer.vercel.app` in Render. The `prod` and `production` profiles now default to this frontend origin, while the shared development default remains `http://localhost:5173`. Explicitly set `APPLICANT_SESSION_SECURE_COOKIE=true` in Render. Configure database, OTP/email, Google, and any enabled payment secrets only in Render's secret environment, never in Vercel's `VITE_*` variables.

The current Google credential-token flow reads `GOOGLE_CLIENT_ID`; if Google sign-in is enabled, set the same public web client ID as `VITE_GOOGLE_CLIENT_ID` in Vercel. No Google client secret is needed by that flow.

## Compatibility limitation

A live credentialed preflight to the supplied Render backend from the Vercel origin returned HTTP 403 before these source changes. The new production profile defaults and explicit Render environment variable above address the source configuration, but require a redeploy and a post-deploy browser preflight check.

## Pending SMTP configuration

Production email OTP delivery is blocked until the Render service owner supplies:

- `SMTP_HOST`
- `SMTP_PORT`
- `SMTP_USERNAME`
- `SMTP_PASSWORD`
- `SMTP_FROM`
- `EMAIL_OTP_ENABLED=true`

These values are deployment secrets and must not be placed in Git, Vercel `VITE_*` variables, or frontend environment files. Email delivery remains unverified until the approved SMTP provider and sender-domain settings pass a post-deploy test.

Authentication cookies currently use `SameSite=Lax` for applicant/onboarding sessions and `SameSite=Strict` for password reset. The supplied Vercel and Render hostnames are cross-site, so credentialed CORS alone does not make these cookies reliably available to browser API calls. Keep the existing cookie policy; use same-site custom domains or obtain a security review before changing it. Authentication, registration, OTP and password-reset flows therefore remain unverified on these production hostnames.
