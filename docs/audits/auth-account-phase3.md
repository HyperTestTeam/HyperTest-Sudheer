# Phase 3 — Optional password creation

Verified 28 November 2026 (Asia/Kolkata). Phase 2 remains the baseline. This implements first-time credential creation only; password login and recovery are intentionally unavailable. The feature is off by default and cannot be enabled under production backend profiles or the normal frontend production mode.

## Delivered behavior

- Trusted authenticated applicants can optionally create a first password within five minutes of their backend session's creation. Each write rechecks session ownership, scope, expiry, revocation, trusted contact verification, account restriction, freshness and existing credentials inside the locked transaction.
- Registration remains password-free. Existing OTP/Google identity resolution, membership and onboarding destinations are reused. No applicant, affiliate, payment or bank records are backfilled.
- Passwords accept 15–128 Unicode code points after NFC normalization, including spaces; malformed Unicode, control characters and blank values are rejected. Values are never trimmed or truncated. There are no composition rules. Client feedback describes length, not a guarantee of resistance to guessing.
- Known common values are rejected locally. HIBP range screening sends only five hexadecimal SHA-1 prefix characters, with response padding requested. The full password, suffix and stored hash are never sent. Screening failure prevents creation and leaves skip available. SHA-1 is solely a breach lookup input, never credential storage.
- Argon2id uses 19 MiB, two iterations, one lane, 16-byte random salt and 32-byte output; pinned Bouncy Castle 1.87 supplies the required implementation. Unique salts and verification were tested with the actual encoder.
- First creation locks applicant then current session, inserts one credential and a value-free `PASSWORD_CREATED` audit event, revokes all applicant sessions, and issues a fresh authenticated session. All database writes share one transaction. The cookie and 201 response are issued after the writer transaction returns successfully.
- The unique applicant constraint is the final duplicate safeguard. Concurrent requests from four separate device sessions produced one winner. Replays using revoked sessions fail; an existing credential cannot be overwritten.
- The screen reuses AuthLayout, AuthInput, AuthButton, AuthError, AuthSuccess, BrandLogo, the existing native Dialog and existing destination resolver. It has password-manager autocomplete, show/hide buttons, matching feedback, skip, retry, stale-authentication handling, and confirmed success with a 1300 ms continuation plus manual Continue. The native modal provides focus containment, Escape and scroll locking; scoped CSS respects reduced motion.
- Fresh OTP/Google login enters optional setup only with the preview flag. Restored sessions retain their existing flow. Configured users immediately continue using the existing destination. The frontend never stores passwords in browser storage or URLs.

## API contracts

Both endpoints inherit the current private/no-store API handling, exact-origin write protection, custom request header and session filter. No email/mobile lookup or request-body applicant ID determines ownership.

| Endpoint | Contract |
| --- | --- |
| `GET /api/v1/applicants/me/password/status` | 200: `configured`, `recentAuthentication`, UTC `serverTime`, `recentAuthenticationExpiresAt`, `eligibleStep`. Session-owned only. |
| `POST /api/v1/applicants/me/password` | JSON `{ "password": "..." }`; 201: `created:true`, `configured:true`, `eligibleStep`; rotated token only in existing HttpOnly cookie. No credential entity/hash in response. |

Creation failures use safe problem details: 400 policy/compromised; 401 untrusted/expired/revoked/foreign session; 403 restricted; 409 already configured; 428 recent authentication required; 429 local hashing concurrency exhausted; 503 breach screening unavailable. Disabled preview returns 404 before querying credential storage. Infrastructure failures retain existing sanitized server handling. Missing principal is rejected by the application filter; standalone controller tests also confirm no service invocation without it.

## Database compatibility and rollout

Read-only inspection found no suitable existing applicant password storage. Main MySQL 8.0.43 schema `zaylope` remains at baseline 9 plus migrations 10–13. V14 popup storage and both V15 tables are absent. The audit contains metadata and aggregate counts only: 28 applicants, two memberships, eight payment orders and six payment transactions. Existing identity anomalies were not changed.

`E:/zaylope/backend/src/main/resources/db/migration/V15__add_optional_applicant_password_credentials.sql` adds:

| Table | Constraints and purpose |
| --- | --- |
| `applicant_password_credentials` | Generated credential ID; unique unsigned applicant FK; ASCII encoded hash; UTC-created/updated timestamps; version >=1. No duplicated identifiers or membership data. |
| `applicant_security_events` | UUID event ID; unsigned applicant FK; event type; UTC occurrence; applicant/time index. No password, token, contact value or hash. |

Both FKs restrict deletion. Existing applicants require no credential row. Existing `ddl-auto=none` is unchanged. New DDL was executed successfully after V14 in fresh isolated MySQL schemas using cloned table definitions, with no source records copied. Actual FK metadata and the unique constraint were verified. Latest retained fixture: `zaylope_phase3_test_854dcbd45118`; earlier fixture `zaylope_phase3_test_bd7e396b2a74` is also retained. No cleanup/drop was performed.

**V15 is prepared, not deployed. Main V14/V15 were not run.** Existing FlywayConfiguration calls migrate on ordinary startup: do not start this checkout against the main schema until the pending migrations have explicit rollout approval. A feature flag does not prevent Flyway DDL. Before rollout, review the actual JDBC target/history, pending V14, backup and table absence; MySQL DDL is not transactionally reversible. If the feature is disabled after deployment, retain credential/audit rows; no destructive down migration is supplied. The tests exercise the SQL scripts directly, not a complete Flyway upgrade rehearsal against a production clone.

## Preview configuration

Backend: `PASSWORD_CREATION_ENABLED=true` with `dev` or `test` only. Default false; enabled production or mixed dev/prod profiles fail startup.

Frontend: `VITE_ENABLE_PASSWORD_CREATION=true` in development/test or explicit `credential-preview` mode. Default false; ordinary production mode excludes the route even when the environment flag is true. Preview assets were built into the existing ignored QA artifact directory; they are not release output.

Example local checks (PowerShell; use an approved isolated database configuration and existing credentials without printing them):

```powershell
# frontend
$env:VITE_ENABLE_PASSWORD_CREATION='true'
npm run build -- --mode credential-preview --outDir qa/artifacts/password-preview
node qa/password-creation-check.cjs
node qa/password-creation-unit.mjs
npm run lint
npm run build
# backend: PHASE3_MYSQL_TEST=true explicitly opts into a NEW fixture schema
.\mvnw.cmd -o '-Dtest=PasswordCreationTest,ApplicantPasswordControllerTest' test
.\mvnw.cmd -o '-Dtest=PasswordCreationMySqlTest' test
```

## Actual verification

Machine-readable evidence: `E:/zaylope/docs/audits/auth-account-phase3-tests.json`, `auth-account-phase3-database.json`, and `phase3-screenshots/results.json`.

| Check | Result and evidence boundary |
| --- | --- |
| Backend selected regressions | **161 distinct tests passed, zero failures/errors/skips** across recorded reports. Includes eight credential policy/service/configuration tests, four controller tests, five real isolated MySQL tests, one main read-only schema audit and 143 existing regressions. |
| Real MySQL | Authorized secure-hash persistence, value-free event, session rotation/revocation, duplicate/no-overwrite, four distinct concurrent sessions, foreign identity, onboarding/unverified identity, null token, expiry, exact five-minute boundary, rollback after revocation and database uniqueness. Actual JPA repositories and TransactionTemplate transactions, not a full running HTTP server. |
| Existing backend flows | OTP five-attempt/security and delivery state, Google controller/verifier, registration, session filters/services/configuration, origin protection, payment/Razorpay service tests, affiliate ID and daily popup regressions passed. Provider calls are mocked; no live payment or OTP/Google provider interaction. |
| New frontend | **15 Chromium scenario groups passed**. Covers visibility, mismatch/length feedback, 44px controls, duplicate submit/loading, malformed 200, compromised/outage errors, stale status and POST, five-minute expiry, skip, configured account, refresh/back/forward, no secret storage, Escape, modal focus containment/centering, manual and exact 1300ms continuation, production route disabled. API responses are mocked. |
| Existing frontend | **Nine authentication foundation browser scenarios**, six login-validation unit tests and one onboarding unit test passed. Password feedback script passed its policy/normalization/flag assertions. |
| Layout | Actual Chromium screenshots at **320, 375, 390, 768, 1024, 1366 and 1920px**; no horizontal overflow. Success screenshots at 390/1366. Reviewed mobile form and desktop success visually; fixed a global-reset centering conflict and asserted centering afterward. |
| Tooling | Frontend `npm run lint`: clean; normal production build and explicit credential-preview build: passed. Backend compilation passed. Existing Mockito dynamic-agent/deprecation warnings remain. |

The five MySQL tests are included once in 161 even though the concurrency fixture was rerun after extending it to separate device sessions. An initial test compile failure (missing test import) was corrected before successful runs. An earlier screenshot rerun hit a transient file-write error; the subsequent complete 15-group run passed. Generated preview files were moved under the existing ignored QA artifacts directory after lint initially included generated output; final lint is clean.

## Screenshots

Actual UI rendering, not mockups. Remote font/provider requests are blocked in the browser fixtures, so screenshots may use the shared font fallback. External font loading itself is unverified.

![Mobile password setup](E:/zaylope/docs/audits/phase3-screenshots/create-password-390.png)

![Desktop success](E:/zaylope/docs/audits/phase3-screenshots/password-success-1366.png)

All widths: `E:/zaylope/docs/audits/phase3-screenshots/create-password-{320,375,390,768,1024,1366,1920}.png`; mobile success: `password-success-390.png` in that directory.

## Phase 3 file inventory

Paths below are absolute. Some edited files already had accepted Phase 2/user changes; those were preserved rather than replaced.

**New backend files** under `E:/zaylope/backend/src/main/java/com/zaylope/registration/credentials/`: `ApplicantPasswordController.java`, `ApplicantPasswordCredential.java`, `ApplicantPasswordCredentialRepository.java`, `ApplicantPasswordPolicy.java`, `ApplicantPasswordService.java`, `ApplicantPasswordWriter.java`, `PasswordBreachChecker.java`, `PasswordCreationConfiguration.java`, `PasswordCreationException.java`, `PwnedPasswordChecker.java`.

**New migration:** `E:/zaylope/backend/src/main/resources/db/migration/V15__add_optional_applicant_password_credentials.sql`.

**Edited backend files:** `E:/zaylope/backend/pom.xml` (BC dependency); `E:/zaylope/backend/src/main/resources/application.properties` (default-off flag); `E:/zaylope/backend/src/main/java/com/zaylope/registration/session/ApplicantAccessSession.java` (freshness/liveness access); `E:/zaylope/backend/src/main/java/com/zaylope/registration/session/ApplicantAccessSessionRepository.java` (locked session query); `E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/diagnostics/AuthenticationSchemaAudit.java` (metadata allowlist only).

**New tests** under `E:/zaylope/backend/src/test/java/com/zaylope/registration/credentials/`: `PasswordCreationTest.java`, `ApplicantPasswordControllerTest.java`, `PasswordCreationMySqlTest.java`.

**New frontend files:** `E:/zaylope/frontend/src/Pages/CreatePassword/CreatePassword.jsx`, `CreatePassword.css` in the same directory; `E:/zaylope/frontend/src/features/auth/passwordCreation.js`; `E:/zaylope/frontend/qa/password-creation-check.cjs`; `E:/zaylope/frontend/qa/password-creation-unit.mjs`.

**Edited frontend files:** `E:/zaylope/frontend/src/App.jsx` (conditional route); `E:/zaylope/frontend/src/Pages/Login/Login.jsx` (preview-only fresh-auth destination); `E:/zaylope/frontend/.env.example`; `E:/zaylope/frontend/qa/support/production-fixture.cjs` (optional artifact directory, existing default preserved).

**Evidence:** this report, its two JSON companions, and `E:/zaylope/docs/audits/phase3-screenshots/`.

## Remaining blockers and Phase 4 readiness

- Main migration approval and controlled deployment are outstanding. No live end-to-end credential creation was attempted against the main schema; full HTTP/cookie/DB integration remains unverified. Transaction tests explicitly use TransactionTemplate around the production writer; controller tests use mocks.
- HIBP parsing, prefix privacy, compromised rejection and outage handling are tested with deterministic fixtures; live service availability, network timeout behavior, organizational provider approval and operational monitoring need release validation. No real password was transmitted. The two-slot hashing guard is per application instance, not a distributed account/IP rate limiter; release requires abuse-budget/load validation and Argon2 capacity measurements.
- Recent authentication currently means a trusted local authenticated session issued within five minutes. It does not force a fresh Google provider interaction or independently verify Google's `auth_time`. Review the purpose-bound step-up policy before production credential enrollment/recovery. Session restoration alone does not renew freshness.
- A response/cookie lost after a successful commit may leave the browser signed out; existing OTP/Google login restores access and configured status prevents overwrite. No credential is rolled back merely because the client disconnected.
- NFC normalization and the 128-code-point cap must be reused consistently in Phase 4 password verification and recovery. Credential version is initialized to one; password change, version-aware session invalidation and recovery consumption are future work.
- Password login, forgot/reset/change password, My Account changes, distributed abuse protection, breach-provider operations and production release controls remain Phase 4 work. Existing passwords have no login UI or verification endpoint in this phase. Keep both flags off until login and recovery ship together.
- No real payment, BANK_ENCRYPTION_KEY change, bank/history mutation, commit or push was performed. No unrelated functionality or files were removed.

Security implementation references: [OWASP Password Storage](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html), [Spring Argon2PasswordEncoder](https://docs.spring.io/spring-security/reference/api/java/org/springframework/security/crypto/argon2/Argon2PasswordEncoder.html), [HIBP Pwned Passwords API](https://haveibeenpwned.com/API/v3#PwnedPasswords), [Bouncy Castle Java releases](https://www.bouncycastle.org/download/bouncy-castle-java/).

Phase 3 implementation stops here. Phase 4 and main-schema migration require separate approval.
