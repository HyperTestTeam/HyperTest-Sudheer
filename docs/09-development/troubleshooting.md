# Developer troubleshooting

## Frontend dependency or build issue

Run `npm ci` from `frontend\` using the checked-in lockfile, then `npm run lint` or `npm run build`. Confirm the selected Node/npm versions. Build output is `frontend\dist\`.

## Backend startup or tests

Run `.\mvnw.cmd -version` from `backend\` to confirm Java and Maven Wrapper. Verify `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` point to an isolated local schema. If Flyway validation fails, stop and inspect migration history/checksums; do not edit the history table or alter applied migrations to force startup.

## API, CORS or session failure

Confirm `VITE_API_BASE_URL` includes `/api/v1`, the backend port is available, `APP_CORS_ALLOWED_ORIGIN` is exact, and the request sends credentials and `X-Zaylope-Request`. Browser cookie behavior can vary with deployment domains; verify `Secure`/`SameSite` settings rather than weakening them.

## Provider issue

Check that OTP, Google, SMTP, Razorpay, document and bank settings are configured for the selected profile. Do not print secret values or live OTPs. Use provider test modes and isolated test identities only.

See [environment variables](environment-variables.md), [API errors](../06-api/error-codes.md), and [deployment runbook](../11-deployment/deployment-runbook.md).
