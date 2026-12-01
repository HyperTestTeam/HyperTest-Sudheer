# Phase 4 — Password login and authentication integration

28 November 2026, Asia/Kolkata. Scope: optional **development preview**, default off. Phase 1–3 reports and implemented identity, credential, session, membership, OTP and Google paths were reused. No account-management or recovery feature was added.

## Implemented workflow

1. Login retains the existing centered authentication layout, branding, Google Identity Services component and registration recovery. An enabled preview adds Password / Verification code selection, one identifier field, password-manager-compatible input and an accessible 44px show/hide control. Switching preserves the identifier, clears the password and sends no code. An issued OTP can return directly to password login without another send.
2. Password login validates/normalizes the identifier using the same email local-part case rules and Indian mobile normalization as existing authentication. A bounded candidate lookup must resolve **exactly one** applicant, and the entered contact itself must be currently trusted/verified. Unverified secondary aliases are deliberately rejected; trusted OTP/Google remain the alternate path. Password authentication never verifies a contact or creates/merges an applicant.
3. Durable identifier/IP budgets run before lookup; a resolved applicant also has an account budget shared across its verified email/mobile aliases. The credential is verified with the existing Argon2id encoder. Unknown accounts and applicants without credentials perform dummy Argon2id verification.
4. The final write locks the applicant, rechecks the contact association, ambiguity, credential version/hash and restriction policy, then rotates the current session and records a value-free success event atomically. Expensive hashing occurs before the transaction. Failed known-account attempts record a separate value-free failure event. No password/hash/contact/token is logged by this path or returned in JSON.
5. Existing membership policy chooses dashboard, payment, payment status or the correct onboarding/recovery step. Restricted accounts get a support message after valid credential verification, with no new session or success UI. Unknown, incorrect and missing credentials have the same public 401 response. The established 400–500 ms public-response timing floor is reused for 401 failures outside transactions/locks, in addition to dummy hashing; this reduces ordinary lookup differences without claiming strict constant-time network behavior.
6. A confirmed password response opens the existing native Dialog with **Login successful!**, **Welcome back to ZayloPe.**, manual Continue and a 1300 ms automatic continuation. Passwords are cleared immediately. No permanent intermediary Welcome page is added. OTP/Google fresh authentication still reaches the private Phase 3 status check; configured users skip the setup form, and users without credentials can create or skip. Existing restored-session behavior is preserved.

## API

`POST /api/v1/auth/password/login`

Request JSON: `identifier`, `password`. Ownership is resolved server-side; no applicant ID is accepted as authority. Success 200 JSON:

```json
{"authenticated":true,"sessionScope":"AUTHENTICATED","eligibleStep":"DASHBOARD"}
```

The session token is issued only through the existing HttpOnly, SameSite=Lax cookie, with existing profile-specific Secure settings. The onboarding cookie is cleared. The response is private/no-store and inherits existing origin/header protection.

| Failure | Response |
| --- | --- |
| Unknown account, wrong password, no credential, unverified/ambiguous contact, invalid credential input, stale credential version | 401 `INVALID_CREDENTIALS`: “Unable to sign in with these details. Check your details or continue with a verification code.” |
| Correct password but restricted account | 403 `ACCOUNT_RESTRICTED`; support guidance, no cookie/session |
| Attempt budget exceeded | 429 `PASSWORD_LOGIN_THROTTLED`, safe `Retry-After`, `serverTime`, `retryAvailableAt`; no account-existence/configuration fields |
| Per-instance hash capacity exhausted | 503 `PASSWORD_LOGIN_BUSY`; retry guidance |
| Feature disabled | 404 `PASSWORD_LOGIN_DISABLED` before lookup/budget storage |
| Database/infrastructure failure | Existing sanitized server handling; no confirmed-success response |

Malformed JSON uses existing MVC error handling. Both request/result diagnostic strings are redacted. The private Phase 3 password status/create contracts are reused unchanged.

## Security and database compatibility

- Enrollment and verification both use NFC normalization and 15–128 Unicode code points, including spaces, without trimming or truncation. No extra composition rule or breach lookup is introduced at login. Argon2id parameters/dependency remain unchanged from Phase 3.
- The existing `otp_abuse_limits` table stores HMAC-pseudonymized counters with disjoint `PASSWORD_LOGIN:` namespaces. Defaults: **five attempts per identifier and applicant, 30 per remote IP, in a 15-minute window**. Successful attempts count too. Counters commit in independent transactions, survive service recreation, and reset when the window expires; there is no indefinite lockout. OTP has its existing independent limits; switching UI methods cannot reset password limits. HMAC uses the existing configured secret, with no new secret/configuration replacement.
- IP is obtained from `getRemoteAddr()`, not arbitrary forwarded headers. Deployment proxy/address trust still requires validation. A local two-slot semaphore bounds Argon2 work per instance; durable counters work across application instances using the same database.
- Current-cookie rotation preserves existing session lifetime and cookie policy. Other independent device sessions are not indiscriminately revoked on an ordinary login. Phase 3 credential creation continues to revoke all sessions as before.
- Credential version/hash are compared again under the applicant lock before session issuance. This protects the verify/write gap. Future password recovery/change writers must use the same applicant lock and increment the credential version; those writers do not exist in Phase 4. No credential version is exposed publicly.
- Existing V15 credential ownership uniqueness, FK restrictions, immutable owner association and UTC timestamp convention remain. No duplicate credential table, applicant record, migration or schema alteration was added. V14/V15 SQL files are unchanged.
- Fresh fixture schemas clone **definitions only** for applicants, sessions, memberships, orders and abuse budgets, then apply V14 followed by V15. Existing rows are never copied. The test-only fixture helper now accepts an allowlisted Phase 4 prefix and clones the existing abuse table.
- Main schema `zaylope` was queried read-only: baseline 9 plus V10–V13; V14/V15 tables still absent. Aggregate counts remain 28 applicants, two memberships, eight orders, six transactions, four bank rows. No bank key, membership/history row or encrypted value was changed. The audit artifact contains metadata/counts, not contact values or credentials.

**Do not start the normal backend against the main schema before migration approval.** Its existing Flyway startup migrates pending versions even with password flags off. This phase did not start Boot or apply main migrations. Fixture schemas are retained; no DROP/reset/cleanup SQL was executed.

## Flags

Backend: `PASSWORD_LOGIN_ENABLED=false` by default. Enable only with `dev` or `test`; enabling under production, mixed dev/prod or an unapproved profile fails startup. Phase 3 `PASSWORD_CREATION_ENABLED` remains separate/default false.

Frontend: `VITE_ENABLE_PASSWORD_LOGIN=false` by default, restricted to development/test or explicit `credential-preview` mode. `VITE_ENABLE_PASSWORD_CREATION` enables optional enrollment separately. The normal production bundle does not expose password controls, even if a password flag is supplied. Both flags must stay off for release until Phase 5 recovery is functional and reviewed.

The existing Google button still calls the official SDK `renderButton`; no substitute was added to product code. Browser QA substitutes only the SDK callback/render function, using an explicitly fake public client ID in the preview build process. This does not authenticate with Google or validate its actual hosted button.

## Actual verification and evidence

Machine-readable results: `E:/zaylope/docs/audits/auth-account-phase4-tests.json`, `auth-account-phase4-database.json`, `auth-account-phase4-http.json`, and `phase4-screenshots/results.json`.

**180 distinct backend tests passed**, with zero failures/errors/skips. The result file combines the rerun 161-test Phase 2/3 baseline, nine new password unit tests, eight isolated MySQL/HTTP integration tests, and two existing public-response timing tests. Repeated runs are counted once per test method.

| Execution | Result and limits |
| --- | --- |
| Password unit tests | Verified normalization/case behavior; verified email/mobile ownership; unverified/ambiguous rejection; valid password/version transfer; unknown/wrong/missing parity and dummy verification; durable-guard delegation; disabled flag; production profile rejection; redacted records. Actual Argon2 encoding/matching with repository/writer doubles. |
| Isolated MySQL/HTTP | Eight integration methods passed with actual MySQL 8.0.43, JPA repositories and Spring transaction proxies. Includes public HTTP login, HttpOnly cookie, session rotation, private status, unauthenticated 401, foreign-origin 403, logout 204, login after logout, safe HTTP 429, session restoration, actual dashboard membership/pending-order destination, credential enrollment then login, restricted 403/no session, expiring durable IP/account limits, concurrent login, credential-creation race/version rejection and audit-failure rollback. |
| Real transport | Embedded Tomcat 11 listens only on loopback with an ephemeral port; Java HttpClient sends real requests to production controllers and origin/session filters. No MockMvc transport for this evidence. A small explicitly registered MVC context avoids Boot, automatic Flyway, scheduled tasks, provider integrations and main-schema startup. OTP challenge/onboarding collaborators are mocked; password service, writer, repositories, session service and filters are real. Breach screening in fixture enrollment is stubbed. |
| Existing backend | Phase 2/3 selected auth/OTP/Google, registration, session, secure-cookie configuration, membership eligibility, payment/Razorpay service, affiliate ID, daily popup and Phase 3 credential tests passed. Providers remain mocked; no payment transaction or message was sent. |
| New browser suite | **15 scenario groups passed** against the built preview. Seven widths (320, 375, 390, 768, 1024, 1366, 1920), no horizontal overflow, 44px show/hide controls, identifier preservation, no automatic OTP, invalid/empty input, autofill attributes, failure/restricted/malformed success handling, slow/duplicate submit, retry deadline and switching, password clearing/storage checks, exact 1300 ms timing, manual/Escape continuation, dashboard/payment routes, optional creation after OTP, configured Google path, issued-OTP switching, back/refresh, registration recovery and production flag-off UI. HTTP API and Google SDK are fixtures here. |
| Existing frontend | Nine authentication foundation browser scenarios, six login-validation unit tests, one onboarding unit test, password feedback assertions and default-off password flag assertion passed. Existing authentication browser regression uses the ordinary production build. |
| Build/lint | Frontend `npm run lint` clean; ordinary production and explicit credential-preview builds passed. Backend compilation and selected regression tests passed. Existing Mockito dynamic-agent/deprecation and Tomcat optional leak-detection warnings remain. |

The initial test run corrected Mockito nested-stubbing errors and an expected 200 where the existing logout contract is 204. Browser timing assertions were adjusted to pause the test clock only after the lazy login screen loaded; screenshot duration no longer advances the timer assertion. Visual review also removed an empty-password error appearing behind confirmed success and corrected suffix spacing. Final recorded runs pass.

Latest isolated fixture: `zaylope_phase4_test_931f464f6dc9`. All generated `zaylope_phase4_test_*` fixtures remain isolated from main. V14/V15 compatibility is tested by executing their SQL in fresh fixtures, not a full production Flyway upgrade rehearsal.

## Screenshots

Actual Chromium rendering of the shipped React preview; remote fonts are blocked by the fixture and may fall back. Google SDK button rendering is a declared test double, not a screenshot of Google's hosted control.

![Mobile password login](E:/zaylope/docs/audits/phase4-screenshots/password-login-390.png)

![Desktop login success](E:/zaylope/docs/audits/phase4-screenshots/login-success-1366.png)

Other evidence: `E:/zaylope/docs/audits/phase4-screenshots/password-login-{320,375,768,1024,1366,1920}.png` and `login-success-390.png` in the same directory.

## Phase 4 files

All paths are absolute; existing Phase 2/3 and unrelated user changes were preserved.

- New backend classes under `E:/zaylope/backend/src/main/java/com/zaylope/registration/credentials/`: `PasswordLoginConfiguration.java`, `PasswordLoginException.java`, `PasswordLoginIdentity.java`, `PasswordLoginAbuseGuard.java`, `PasswordLoginWriter.java`, `PasswordLoginService.java`, `PasswordLoginController.java`.
- Edited credential internals: `E:/zaylope/backend/src/main/java/com/zaylope/registration/credentials/ApplicantPasswordCredential.java` and `ApplicantPasswordCredentialRepository.java` in the same directory: internal verifier access and owner lookup, no new API exposure.
- Edited existing timing helper: `E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/LoginOtpResponseTiming.java`: public reusable access, unchanged timing algorithm. Edited `E:/zaylope/backend/src/main/resources/application.properties`: default-off login flag.
- New tests: `E:/zaylope/backend/src/test/java/com/zaylope/registration/credentials/PasswordLoginTest.java`, `PasswordLoginMySqlHttpTest.java` in the same directory. Edited `PasswordCreationMySqlTest.java` there to reuse its isolated fixture setup with an allowlisted prefix/additional cloned definition.
- Edited `E:/zaylope/frontend/src/Pages/Login/Login.jsx` and `Login.css`: preview method switch/password flow and existing-theme controls. Edited `E:/zaylope/frontend/src/Pages/CreatePassword/CreatePassword.jsx`: preview disclaimer reflects recovery being unavailable when password login is enabled. Edited `E:/zaylope/frontend/.env.example`: default-off flag.
- New frontend files: `E:/zaylope/frontend/src/features/auth/passwordLogin.js`, `E:/zaylope/frontend/qa/password-login-check.cjs`, `E:/zaylope/frontend/qa/password-login-unit.mjs`.
- Evidence: this report, three Phase 4 JSON companions and `E:/zaylope/docs/audits/phase4-screenshots/`. Build outputs remain in the existing ignored frontend QA artifacts/dist directories and backend target directory.

## Blockers and Phase 5 readiness

- Main V14/V15 migration approval/deployment is outstanding. Main startup was intentionally not attempted. Schema compatibility against the actual target must be reviewed again before deployment.
- Forgot/reset/change password and My Account enhancements remain unimplemented, with no nonfunctional forgot-password control. Phase 5 must implement purpose-bound, single-use recovery authorization, expiration, abuse limits, atomic credential version changes and safe session invalidation before enabling password authentication publicly.
- This is a tested dev preview, not a production-readiness claim. Live HTTPS/Secure-cookie/proxy behavior, real Google SDK/provider authentication, SMS/email delivery, breach-provider operations, password-manager browser integration, cross-engine/physical-device behavior, production load/capacity and statistical timing-side-channel evaluation remain unverified. The HTTP harness is real transport against isolated storage, not the entire production Boot deployment.
- Current account limits count all attempts and can throttle a valid user temporarily; OTP remains an independently protected alternative. Review these initial limits and retained pseudonymous budget/audit data under the operational retention policy. No distributed Argon2 concurrency semaphore or counter cleanup/retention job was added.
- The response floor masks routine lookup latency; overloaded queries, network variation and database outages can exceed it. It is not proof of constant-time authentication. The local servlet threads used for the floor and hashing capacity require deployment load testing.
- Phase 3 recent authentication is still based on local authenticated-session issuance, not forced fresh Google provider interaction. Review that step-up policy before production recovery/enrollment.
- Future credential updates must preserve NFC policy, increment versions and honor the applicant lock. Existing independent sessions are retained on ordinary login; recovery/change revocation policy belongs to Phase 5. A lost successful response/cookie may require signing in again; it never causes a fabricated UI success.
- BANK_ENCRYPTION_KEY, encrypted bank records, existing membership/payment history, permanent affiliate IDs and registration rules were not changed. No live payment, secret output, destructive database operation, commit or push occurred.

Phase 4 stops here. Phase 5 and main-schema migration require separate approval.
