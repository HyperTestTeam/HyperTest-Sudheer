# Phase 5 — Password recovery, reset and change

Subsequent local-workflow correction: explicit loopback-only mock recovery on the existing `zaylope` database is now supported. See `E:/zaylope/docs/audits/local-otp-restoration.md` for the opt-in guards, startup commands, focused test evidence and outstanding original-bank-key startup blocker. Historical delivery limitations below describe the Phase 5 run before that correction.

Completed 28 November 2026, Asia/Kolkata. Scope: development preview only, with coordinated default-off flags. Existing Phase 1–4 architecture and reports were reused; registration, OTP/Google login, membership, affiliate IDs, payments and dashboard routing were preserved. No My Account redesign was added.

## Implemented behavior

- Forgot password is connected from the password-login form only when all password preview flags are enabled. Dedicated request, recovery verification, reset and authenticated change screens reuse AuthLayout, shared controls, OTP input, typography and existing colors. New shared `PasswordFields` is also used by Phase 3 creation; shared `PasswordSuccessDialog` composes the existing native Dialog/AuthSuccess components.
- Recovery requires an unambiguous **currently verified entered contact** and an existing credential. Unverified secondary contacts, unknown accounts, missing credentials and restricted accounts cannot obtain recovery proof. Public requests have the same generic response shape and no registered destination or configuration disclosure. They never create applicants.
- The existing OTP service/table now supports the separate `PASSWORD_RESET` purpose. OTP hashes bind purpose, applicant, issuance, channel and destination. Five incorrect codes lock an issuance. Existing resend cooldown and durable destination/IP budgets remain independent. Login/registration/Google-link OTPs cannot authorize reset. Concurrent verification produces one reset capability.
- Successful OTP verification consumes the OTP and issues only a five-minute reset capability. It does **not** establish a normal authenticated session. The capability is delivered solely in `ZAYLOPE_PASSWORD_RESET`, an HttpOnly, SameSite=Strict cookie scoped to `/api/v1/auth/password/reset`; Secure follows existing profile configuration. It never appears in JSON, JavaScript, URLs, localStorage or sessionStorage.
- The capability consists of an indexed issuance selector and a cryptographically random 256-bit secret. Only its purpose-separated HMAC is stored, in the existing auth-challenge table under `PASSWORD_RESET_AUTH`. The stored binding includes applicant, verified channel/contact and credential version. One row per applicant/purpose ensures a newer authorization supersedes the previous one. Selector lookups reuse the existing unique issuance index; no scan-by-secret or new table is needed.
- Reset validates the capability before expensive work and again inside the final locked transaction. It replaces the existing Argon2id hash, increments credential version, invalidates reset OTP/capability rows and revokes all normal sessions atomically. Cookies are cleared after commit. The user returns to login and must authenticate; no session is automatically issued.
- Change requires a live authenticated owner session, authentication issued within the existing five-minute window, and the correct current password. It rejects reuse, applies the same policy, rechecks session and credential version/hash under the applicant lock, increments the version, invalidates reset authorizations, revokes existing sessions and issues a fresh current session. An account without a credential receives the existing Create Password route, not a second creation mechanism.
- Both updates use the Phase 3 NFC normalization, 15–128 Unicode code-point policy, spaces/passphrase support, common/breached-password screening and Argon2id parameters. Screening is fail-closed: an outage prevents the update; the password is not sent to the breach provider. Only the existing five-character hash prefix mechanism is used.
- Confirmed reset/change responses open the required success dialog with exact requested titles/descriptions. A cleaned-up 1300 ms timer and accessible immediate Continue action navigate once. Reset returns to login; change uses the existing backend destination resolver without adding a Welcome page or clearing daily popup eligibility.

## API contracts

All writes inherit the existing origin/custom-header protection; private change inherits the session filter. Responses inherit private/no-store API headers. Applicant IDs in request bodies never determine ownership. Request diagnostic strings are redacted, and credential entities/tokens are not serialized as response bodies.

| Endpoint | Request and confirmed response |
| --- | --- |
| `POST /api/v1/auth/password/reset/request` | `{identifier}`; generic accepted/challenge ID, server time, expiry and resend metadata. Acceptance does not promise actual delivery or account existence. Clears the browser's old reset cookie. |
| `POST /api/v1/auth/password/reset/verify` | `{identifier, challengeId, code}`; `{authorized:true, expiresAt}` plus the reset cookie only. No normal authentication/session response. |
| `GET /api/v1/auth/password/reset/status` | Reset cookie only; `{authorized:true, serverTime, expiresAt}`. No arbitrary-identifier status lookup. |
| `POST /api/v1/auth/password/reset/confirm` | `{password}` plus reset cookie; `{updated:true, eligibleStep:null}` after commit. Clears reset, applicant and onboarding cookies. |
| `POST /api/v1/applicants/me/password/change` | `{currentPassword, password}` plus authenticated cookie; `{updated:true, eligibleStep}` plus rotated applicant cookie after commit. |

Errors reuse safe problem responses: invalid/expired OTP 400, fifth-attempt/budget exhaustion 429, missing/expired/used reset authorization or session 401, recent authentication required 428, no existing password 409 `PASSWORD_NOT_CONFIGURED`, wrong current password/reuse/policy/compromised value 400, unavailable screening/delivery 503, disabled preview 404. Known private account limits during public issuance return generic unbacked challenge metadata. No public response says whether a password exists.

The frontend validates and handles loading, duplicate submit, failures, malformed success, expiry, attempt locks, resend timing, password visibility/matching and fresh private status. History state contains only untrusted public challenge metadata/identifier so verification can survive refresh; OTP digits and reset capabilities are excluded. Controlled password values are cleared after success or expiry and discarded on unmount. Refresh clears password/OTP inputs.

## Security controls and transaction behavior

- All credential-changing writers use the existing applicant lock before dependent session/authorization locks. Credential version/hash is rechecked before session issuance, so a login verified against a superseded credential cannot finish after reset/change.
- OTP consumption and reset capability issuance share a transaction. Reset/change credential update, authorization invalidation, session revocation and security audit events also share one transaction. Failed database transactions restore all of these together: no partially updated credential can coexist with a reusable authorization. A fully rolled-back attempt can be retried using the still-valid capability until expiry; policy/screening failures do not consume it. Successful consumption cannot be replayed.
- Public request/verify responses reuse the existing 400–500 ms response floor outside transactions. OTP comparison remains purpose-bound HMAC comparison. This reduces routine latency differences; it does not establish constant-time network behavior under overload.
- Recovery reuses durable OTP send/attempt/IP budgets and adds a separate five-per-15-minute account issuance budget. Confirmation has a separate 30-per-15-minute IP budget. Change has separate five-per-account and 30-per-IP budgets. All counters are HMAC-pseudonymized in the existing `otp_abuse_limits` table; no raw identifier/IP/password is added there. A two-slot per-instance semaphore bounds recovery hashing/screening work.
- A real concurrency test found a lock-upgrade deadlock in duplicate budget initialization (`INSERT IGNORE`, followed by `SELECT FOR UPDATE`). Password and OTP budget initialization now uses an exclusive-lock upsert before the locked read. Final reset and concurrent OTP tests pass; counters and windows are retained, not reset by switching authentication methods.
- Browser origin restrictions, server-authoritative ownership, existing Secure production cookie guards and normal session expiry/revocation remain. Reset capabilities have no normal-session scope and cannot access applicant APIs.

## Notifications and unavailable recovery

Every committed reset/change writes `PASSWORD_NOTICE_PENDING` and publishes a value-free security event. An after-commit listener attempts a static security notice through configured SMTP **only to a currently trusted email**, without a password, OTP, reset secret or login link. It records `PASSWORD_NOTICE_ACCEPTED`, `PASSWORD_NOTICE_FAILED` or `PASSWORD_NOTICE_UNAVAILABLE`. SMTP acceptance is not proof of inbox delivery. Failure never rolls back the committed password change.

No SMS security adapter was invented. Real SMS recovery remains unresolved. Recovery refuses disabled channels and development OTP sinks instead of treating them as successful delivery. A provider failure through the existing OTP dispatcher invalidates the failed issuance. Tests use controlled providers, not real email/SMS delivery.

If no working trusted recovery channel exists, use an already available trusted OTP/Google path or contact `support@zaylope.com` through the existing support link. Support must use an approved independent identity-verification process before restoring any trusted channel. This phase adds no support bypass, unverified-contact fallback, direct database password repair or account merge. The detailed operator policy still needs approval.

Notification processing is best effort after commit. There is no durable delivery outbox, automatic retry or exactly-once delivery guarantee; a process crash can leave a pending event without a terminal notice result. Operational handling of pending/failed notices remains a release limitation.

## Database inspection and compatibility

No migration or new table is required. Existing auth challenge columns are sufficient: `purpose VARCHAR(24)` accommodates both new purposes; existing hash fields hold 64-character HMACs; issuance IDs remain UUID selectors. Existing unique applicant/purpose and issuance constraints, expiry index, credential owner uniqueness/FK and credential version are reused. No historical migration was edited or replayed.

**Current main state differs from older reports.** The read-only audit during this resumed task found V14 and V15 already present, with Flyway history through V15 and zero password credential/security-event rows. Earlier reports recorded those versions as pending. This task did **not** apply them or identify who applied them. Current aggregate counts: 28 applicants, two memberships, eight payment orders, six payment transactions and four bank rows. The audit contains metadata/aggregate integrity data, not personal values or secrets. No main records were changed by these checks.

All integration DDL/writes used fresh, allowlisted `zaylope_phase5_test_*` schemas with cloned definitions only. V14 followed by V15 was executed in those isolated schemas, not against main. Existing Phase 3/4 isolated tests were also rerun. Fixtures use explicit UTC JDBC/session settings alongside Hibernate UTC; expiry tests initially exposed the need for that alignment. Main/global connection settings were not changed. Production JDBC/session UTC behavior must be validated before release.

Latest Phase 5 fixture: `zaylope_phase5_test_abdf50ad0332`. Fixtures are retained; no DROP/reset/cleanup was performed. Deploy compatible code to all instances before enabling new challenge purposes: older binaries do not understand the new enum values. No automatic down migration/deletion is supplied. Normal backend startup still has existing Flyway behavior and must follow deployment approval controls.

## Feature flags and routes

Backend `PASSWORD_RECOVERY_ENABLED=false` is the new default. Enabling it requires the existing password-login and password-creation flags plus an explicit dev/test profile. Production/mixed production profiles are rejected. Existing creation/login restrictions remain.

Frontend recovery requires all three flags: `VITE_ENABLE_PASSWORD_CREATION`, `VITE_ENABLE_PASSWORD_LOGIN`, `VITE_ENABLE_PASSWORD_RECOVERY`. Defaults are false; production mode excludes the controls/routes even if variables are supplied. Preview routes are `/forgot-password`, `/forgot-password/verify`, `/reset-password`, `/change-password`. Change is a reusable direct route for future My Account integration; no My Account navigation or redesign was added. Keep previews off until deployment validation is approved.

## Actual tests and HTTP evidence

**214 distinct backend tests passed, zero failures/errors/skips**, counted from the latest selected Surefire reports. The complete selected run passed 213 tests; the subsequent targeted run passed all 14 recovery integration methods after adding the direct reset/change race, increasing the distinct total by one. Evidence: `E:/zaylope/docs/audits/auth-account-phase5-tests.json`.

| Verification | Actual result and boundary |
| --- | --- |
| New unit tests | Six tests: coordinated flags/profiles, disabled feature isolation, no-password/stale-auth handling, wrong current password/reuse checks, screening outage preventing write, redacted diagnostics. Actual encoder where applicable; service/repository collaborators mocked. |
| New MySQL/HTTP tests | Fourteen methods with actual MySQL 8.0.43, JPA repositories, Spring transaction proxies and real loopback Tomcat HTTP. Generic unknown/no-password/unverified response parity; disabled SMS; valid recovery; OTP five-attempt lock/cooldown; cross-contact/purpose/expiry/replay; tampered/missing/expired capability; concurrent OTP consumption; concurrent confirms; password validation/Unicode hash persistence; old/new password login; session revocation; current-password/reuse/recent-auth checks; foreign body applicant ignored; reset/login and reset/change races; atomic rollback; SMTP failure; mobile-only unavailable-notice outcome; no-password change refused. |
| Real transport | HttpClient → ephemeral loopback Tomcat → production controllers/filters/services → isolated MySQL. Recovery request/verify/reset return 200; replay and old-password login 401; new-password login 200; reset never automatically authenticates. Provider interfaces are mocked, including OTP delivery, SMTP and breach screening. The actual after-commit dispatcher/listener flow runs with a synchronous test executor for deterministic assertions. |
| Existing backend regression | The 180-test Phase 4 baseline reran, including auth/OTP/Google, registration, membership/payment service tests, session/cookie/origin controls, Phase 3 credentials and Phase 4 isolated HTTP tests. Fourteen additional existing delivery/configuration/abuse tests passed. No live payment/provider call was made. |
| New browser suite | **15 scenario groups passed**: forgot navigation, identifier validation, request outage, OTP autofill/lock/resend, refresh, malformed verification/update, shared fields/policy/matching/visibility, screening failure, duplicate prevention, success/modal/focus/1300 ms continuation, new-password login UI, expired/missing reset status, current password/reuse, stale reauthentication/no-password creation route, cleared secrets/history, expiry and production flag-off behavior. API/provider responses are mocked here. |
| Frontend regression | **15 creation + 15 password-login + nine authentication-foundation browser groups passed**: 54 browser groups total including recovery. Six login-validation tests, one onboarding test, password-feedback assertions and default-off flag assertion passed. |
| Responsive/build | All four new screens rendered at 320, 375, 390, 768, 1024, 1366 and 1920px without horizontal overflow. Frontend lint clean; production and preview builds passed. Backend compilation passed. Screenshots were inspected; scoped CSS resolves password suffix positioning across route/style load order. |

Machine-readable evidence: `E:/zaylope/docs/audits/auth-account-phase5-http.json`, `auth-account-phase5-database.json`, `phase5-screenshots/results.json`. Build/test logs remain under backend target and frontend ignored QA artifacts. Existing Mockito/Tomcat warning messages remain.

The first run corrected an authorization-selector variable collision. Expiry fixture failures were corrected by explicitly using UTC test connections. A resumed concurrency run found and fixed the real budget lock-upgrade deadlock. Browser resend assertions now wait for the asynchronous cleared input. A locked older screenshot output path was avoided using a new Phase 5 creation-regression evidence directory. Final recorded checks pass; these intermediate failures are not counted as successes.

## Actual screenshots

32 new-screen/success PNGs are in `E:/zaylope/docs/audits/phase5-screenshots/`; the creation regression has its own subdirectory. These are actual Chromium renders of the React preview with API fixtures, not design mockups. Remote fonts may use the shared fallback; Google SDK rendering is a test double.

![Mobile reset screen](E:/zaylope/docs/audits/phase5-screenshots/reset-password-390.png)

![Mobile change screen](E:/zaylope/docs/audits/phase5-screenshots/change-password-390.png)

![Desktop reset success](E:/zaylope/docs/audits/phase5-screenshots/reset-success-1366.png)

Other files use `forgot-password-{width}.png`, `recovery-otp-{width}.png`, `reset-password-{width}.png`, `change-password-{width}.png`; reset/change success screenshots are at 390 and 1366px.

## Phase 5 changed files

Paths are absolute. Existing unrelated edits, including development OTP-console work observed when resuming, were preserved and are not claimed as Phase 5 implementation.

- New backend files under `E:/zaylope/backend/src/main/java/com/zaylope/registration/credentials/`: `PasswordRecoveryConfiguration.java`, `PasswordRecoveryController.java`, `PasswordRecoveryService.java`, `PasswordRecoveryWriter.java`, `PasswordSecurityEvent.java`, `PasswordSecurityNotifier.java`.
- Edited backend files: `E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantAuthChallenge.java` (purposes/capability renewal), `ApplicantAuthChallengeService.java` there (reuse OTP issuance/consumption), `LoginOtpDeliveryStateService.java` there (dispatch password-recovery OTP), `LoginOtpDispatchEvent.java` there (public event access, preserving other edits); `E:/zaylope/backend/src/main/java/com/zaylope/registration/credentials/ApplicantPasswordCredential.java` (transactional version/hash update), `PasswordLoginAbuseGuard.java` there (operation budgets/exclusive upsert); `E:/zaylope/backend/src/main/java/com/zaylope/registration/verification/OtpAbuseGuard.java` (exclusive upsert); `E:/zaylope/backend/src/main/resources/application.properties` (default-off flag).
- New backend tests: `E:/zaylope/backend/src/test/java/com/zaylope/registration/credentials/PasswordRecoveryTest.java`, `PasswordRecoveryMySqlHttpTest.java` there. Edited `PasswordCreationMySqlTest.java` and `PasswordLoginMySqlHttpTest.java` there to reuse allowlisted isolated UTC fixtures and explicitly registered HTTP beans. No Boot/main startup is introduced by these helpers.
- New frontend files: `E:/zaylope/frontend/src/Pages/PasswordRecovery/ForgotPassword.jsx`, `PasswordUpdatePage.jsx`, `PasswordRecovery.css` there; `E:/zaylope/frontend/src/features/auth/PasswordFields.jsx`, `PasswordSuccessDialog.jsx`, `passwordRecovery.js` there; `E:/zaylope/frontend/qa/password-recovery-check.cjs`.
- Edited frontend files: `E:/zaylope/frontend/src/App.jsx` (gated routes); `E:/zaylope/frontend/src/Pages/Login/Login.jsx` (gated forgot link); `E:/zaylope/frontend/src/Pages/CreatePassword/CreatePassword.jsx` (shared fields/accurate enabled-preview copy), `CreatePassword.css` there (shared route links); `E:/zaylope/frontend/.env.example`; `E:/zaylope/frontend/qa/password-creation-check.cjs` (optional evidence directory).
- Evidence created: this report, three Phase 5 JSON companions and `E:/zaylope/docs/audits/phase5-screenshots/`. No migration, package dependency, bank key or payment implementation was changed.

## Remaining blockers and Phase 6 readiness

- All password features remain development previews, default off. Production enablement requires separate deployment approval, secure transport/cookie/proxy validation, UTC connection validation, load/abuse/timing evaluation and operational monitoring. No full production Boot deployment was started for these tests.
- Actual SMS delivery is unresolved. Live SMTP delivery/inbox receipt, real OTP providers, Google authentication and live HIBP availability were not verified. Breach outages are tested as fail-closed; notices are tested as post-commit best effort with recorded failures/unavailability.
- A durable notification outbox/retry process and approved support identity-verification/retention policies remain operational work. No support bypass or fake successful delivery is supplied.
- Password managers were checked through paste-compatible fields/autocomplete attributes, not external vault integrations. Physical devices and Firefox/WebKit were not tested. Browser API tests and real HTTP/MySQL tests are separate; no claim is made of a full browser-to-live-provider end-to-end run.
- The inherited recent-authentication policy uses local session issuance time rather than forced Google provider `auth_time`; review step-up requirements before deployment. Current-password proof is additionally required for change.
- Main V14/V15 are already present at audit time; this task performed no main-schema migration or data update. Recheck actual history and new-purpose compatibility during deployment. No destructive Git/database operation, credential exposure, live payment, commit or push was performed.

Phase 5 stops here. Phase 6 My Account integration and production deployment require separate approval.
