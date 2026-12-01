# Database-driven password availability refinement

28 November 2026. Targeted changes to the existing Phase B implementation; approved UI retained. No new authentication service, API, migration, credential table, applicant identity or password-created flag. No commit/push, real gateway or Phase 6 work.

## Fixed

The private password-status path previously used `existsByApplicantId`: any credential row, including an unusable encoding/version, counted as configured. Password login also attempted verification against arbitrary stored encodings before handling parse failures.

- `ApplicantPasswordCredential.isUsableForAuthentication()` now checks a positive credential version, supported Argon2id v19 encoding, canonical Base64 salt/hash and bounded cost parameters. Salt/hash decoding checks are structural, not proof that an entered password matches. Actual login still performs Argon2 verification. The current generated encoding (19,456 KiB, two iterations, one lane, 16-byte salt, 32-byte hash) passes. Accepted bounds are memory 19,456–262,144 KiB, iterations 2–10, lanes 1–8, salt 16–64 bytes and hash 32–64 bytes. A future encoder change must remain within this validated contract or be reviewed with it.
- The authenticated, session-owned status query reads the credential associated with that applicant. Absent row returns `configured:false`; valid row returns `configured:true`. A corrupt row returns **503 PASSWORD_STATUS_UNAVAILABLE**, never false. Thus corruption cannot open an overwrite path or falsely advertise a working password.
- Password login uses the existing dummy-hash verification and generic **401 INVALID_CREDENTIALS** for unusable credentials, as for unknown/missing/wrong credentials. The locked login writer checks integrity again alongside the existing version/hash/identity checks.
- Existing applicant/session locking, unique owner constraint, transaction boundaries and session rotation remain unchanged. Concurrent creation has one winner. An existing valid password still receives **409** on attempted creation; corrupt rows remain untouched and creation fails closed.
- Login method reset now also clears the previous verified destination and creation intent, alongside the existing OTP/challenge cleanup. Intent remains navigation-only.

## Existing workflow retained and verified

Both OTP buttons remain unavailable until six digits are entered and invoke the existing backend verification endpoint. Only a confirmed authenticated response permits continuation:

| Authenticated outcome | Behavior verified in Chromium with real HTTP/MySQL |
|---|---|
| No password, Verify & Create | Private eligibility check then optional creation |
| Existing password, Verify & Create | Private `configured:true`, authorized destination, no overwrite form |
| No password, Verify & Sign In | Authorized destination, no forced creation |
| Existing password, Verify & Sign In | Authorized destination directly |

Password login remains independently selectable before sending an OTP. Public screens/API responses never expose password availability or hashes. Identifier preservation, clearing irrelevant secrets, optional Skip, existing Google integration, 15–128-character policy, password recovery and membership destination resolver remain in place. Password creation still confirms committed save, rotates the session, shows the shared 1300ms success dialog and refreshes backend session state before destination navigation.

**Abandoned challenge policy:** switching methods removes the challenge metadata and code from this client and ignores stale requests. It does not add an unauthenticated cancellation endpoint or revoke another tab's proof. The unconsumed server challenge retains its existing five-minute expiry; resend replaces its issuance ID/hash and the old issuance cannot verify. A code is never persisted in browser storage. Successful consumption remains single-use. This deliberately preserves the current server security model and cooldowns.

## Database relationships and actual state

[Read-only main-schema evidence](password-availability-main-schema.json): database **zaylope**, read-only connection, `uk_applicant_password_owner` and `fk_applicant_password_owner` confirmed. Main credential row count was **0**, invalid-version count **0**, missing-encoding count **0**. No customer contacts, hashes or credentials are included in this evidence. Therefore successful populated-credential tests below use synthetic isolated records, not existing main-schema users.

Existing V15 defines:

- `applicant_password_credentials.credential_id` primary key.
- Unique `applicant_id` → `applicants.applicant_id`, foreign key `ON DELETE RESTRICT`: one optional credential per existing applicant.
- Non-null hash/timestamps and `credential_version >= 1`. Reset/change increment the version; login rechecks it under the applicant lock.
- Existing `applicant_security_events` owner relationship and events remain unchanged.

No application schema or migration change. The existing integration harness creates isolated synthetic schemas from definitions only, with no copied customer rows. Failed fixture runs were corrected and successful selections rerun; these test schemas are retained under the harness's existing no-drop policy. The application database remains zaylope.

## Executed tests

**Backend: 103 passing tests**, no failures/errors/skips in the final executed selections:

- **86** selected credential/controller, authentication foundation, OTP delivery/configuration, session and registration tests. Includes new corrupt hash/version rejection and a fault-injected database-outage **503** without success/configuration disclosure.
- **16** real loopback Tomcat/MySQL tests, including the full recovery suite, new availability/concurrent creation test and Chromium workflow test. Concurrent requests produced exactly one **201**; other requests safely reject with **401/409**, or **429** when hashing capacity is busy. No limits were relaxed.
- **1** additional real HTTP resend/secondary-lookup test: immediate resend throttled, fixture clock advanced past the real cooldown, new issuance succeeds, old issuance/replay rejected, verified email proof required and unverified mobile remains unverified.

The 16-case run includes actual database rows/constraints, no-password/configured/corrupt cases, same applicant through mobile/email, duplicate/concurrent creation and overwrite rejection, recovery invalid/expired/cross-purpose/replayed proof, five wrong attempts, reset authorization races, password reset, old/new login and session revocation. Main MySQL was not stopped to simulate an outage; outage handling was fault-injected at the controller/advice boundary. Fixture clock advancement is test-only.

**Frontend:** 17 named validation/login unit tests plus the password policy/feature-gate/session-preference assertion suites passed. **Lint passed without warnings; production build passed.** No packages added.

**Browser:** 15 password-login regression groups plus 7 unified groups passed (**22** groups). The latter checks **50 actual app layouts** across 320, 375, 390, 430, 768, 1024, 1280, 1366, 1440 and 1920px; no horizontal overflow or measured clipped placeholders, 44px right-aligned eyes, keyboard behavior, optional setup/Skip and post-proof private status. Create Password still fits **1366×768**. Axe Create Password main-content scan reports no WCAG A/AA violations. These fixture-based browser checks are distinct from actual backend integration below.

**Real HTTP browser integration:** [10 workflow groups and redacted method/path/status evidence](password-availability-http/results.json). Chromium submits to real production controllers/services through loopback Tomcat against isolated MySQL. It verifies all four OTP intent/credential combinations, Skip, creation **201**, change **200**, old password **401**, correct password **200**, email recovery verification **200**, reset **200** and subsequent login **200**. Java then verifies subsequent mobile and email OTP login after Skip resolve to the same applicant, with replay rejection and no credential created by Skip.

The explicitly authorized synthetic fixture delegates delivery to the actual DevelopmentOtpDelivery console adapter; [redacted console line counts](password-availability-http/console-evidence.json) confirm both channels. Codes reach Chromium through private process stdin, not a public retrieval endpoint, URL, storage or screenshot. External breach/provider checks are fixture doubles; no real gateway authentication is claimed.

Existing active/unpaid/pending-payment navigation and Google callback behavior are covered by the password-login browser regression. Unchanged Razorpay/payment regressions from Phase B were reused, not rerun unnecessarily; no live payment was made.

## Screenshots

The approved layout is preserved; this refinement changes credential validation and integration rather than redesigning screens.

- Before: [Phase B desktop creation](phase-b-screenshots/unified/create-password-1366.png). After: [actual HTTP desktop creation](password-availability-http/create-desktop.png).
- After, before entering any code: [existing password / Create intent](password-availability-http/otp-create-existing-mobile.png), [existing password / Sign In](password-availability-http/otp-sign-in-existing-mobile.png), [no password / Sign In](password-availability-http/otp-sign-in-no-password-mobile.png).
- [Returning password login, desktop](password-availability-screenshots/login/password-login-1366.png), [mobile](password-availability-screenshots/login/password-login-390.png).

External fonts/Google SDK are blocked in deterministic layout fixtures, so screenshots use the existing font stack's system fallback. The Google rendering/callback regression uses a clearly identified SDK double, not a live Google account.

## Actual changed files

Production:

- `backend/src/main/java/com/zaylope/registration/credentials/ApplicantPasswordCredential.java`: supported encoding/version integrity check.
- `backend/src/main/java/com/zaylope/registration/credentials/ApplicantPasswordWriter.java`: private database-driven availability, corrupt-row fail-closed behavior.
- `backend/src/main/java/com/zaylope/registration/credentials/PasswordLoginService.java`: generic dummy-hash rejection for corrupt records.
- `backend/src/main/java/com/zaylope/registration/credentials/PasswordLoginWriter.java`: locked integrity recheck.
- `frontend/src/Pages/Login/Login.jsx`: clear stale destination/intent during method reset; document existing challenge retirement policy.

Tests:

- `backend/src/test/java/com/zaylope/registration/credentials/PasswordCreationTest.java`, `PasswordLoginTest.java`, `ApplicantPasswordControllerTest.java`: integrity/version and unavailable-database cases.
- `backend/src/test/java/com/zaylope/registration/credentials/PasswordCreationMySqlTest.java`: read-only aggregate main-schema check; adjustable isolated fixture clock.
- `backend/src/test/java/com/zaylope/registration/credentials/PasswordRecoveryMySqlHttpTest.java`: real OTP controller wiring in the fixture, database/concurrency/resend/secondary-lookup tests and expanded real-browser cases. Synthetic delivery configuration changes are test-only.
- `frontend/qa/unified-auth-http-check.cjs`: all OTP intent/configured combinations, safe screenshots and dedicated evidence output.
- This report and generated redacted JSON/screenshots under `docs/audits/password-availability-*`. No stylesheet, launcher or migration changed.

## Remaining limits

- Main-schema credential table is empty and no existing verified synthetic smoke account has been identified. Success against existing main-schema users is not claimed; real customer records were not used or changed.
- Abandoned challenges expire/reissue under existing rules; method switching does not immediately cancel a server challenge. Cross-device/permanent prompt preferences remain outside this scope.
- Live Google authorization, real SMS/email delivery, downloaded-font metrics and manual assistive-technology/device checks remain unverified. Existing production preview gates remain intact.
- No encryption key replacement, database reset, gateway integration, commit/push or Phase 6 work occurred.

Local startup remains unchanged: from `E:\zaylope\backend`, run `powershell -NoProfile -ExecutionPolicy Bypass -File .\start-local-auth.ps1 -SyntheticAccounts`. Enter any original key only at the launcher's private prompt; do not replace it. Frontend uses the existing three `VITE_ENABLE_PASSWORD_*` development flags and `npm run dev -- --host localhost --port 5173 --strictPort`, as recorded in the Phase B report.
