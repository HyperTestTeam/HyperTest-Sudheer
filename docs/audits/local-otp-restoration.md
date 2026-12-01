# Local OTP restoration — remaining gap and fix

Latest follow-up: `E:/zaylope/docs/audits/mock-otp-validation.md` records 51 passing focused tests, default-off dev mock delivery and the required `-SyntheticAccounts` acknowledgement. The 24-test evidence below is the earlier restoration run.

28 November 2026. No Phase 6 work, new database, migration, main record update, commit or push was performed.

## Current status

The configuration/code blockers are fixed and **24 focused tests pass**. A fresh full-application run on main `zaylope` is **not yet verified**: the original `BANK_ENCRYPTION_KEY` is absent from this session's Process/User/Machine environment. It must be supplied privately from its original source. It was not generated, replaced or printed. Backend port 8080 was not listening when checked.

Previously completed Phase 5 evidence remains valid for the password/OTP services and isolated real HTTP flows. It does not prove a fresh complete local run on main. No full audit, browser suite or old database integration suite was repeated for this follow-up.

## Fixed blockers

1. Console OTP retrieval previously rejected `zaylope` and required a test database. New default-off `OTP_MOCK_LOCAL_APPLICATION=true` permits the existing mock capture adapter on **loopback MySQL `/zaylope` only**, with explicit dev/test, mock delivery, console opt-in and loopback server binding. Remote DBs, non-loopback binding, production and staging are rejected. Existing test-database behavior is retained; main without the new opt-in still rejects console capture.
2. Password recovery previously rejected every mock adapter. It now permits the explicitly enabled DevelopmentOtpDelivery capture mode. A silent development sink still fails safely; real/unconfigured delivery behavior is unchanged. Purpose-bound OTPs, trusted contacts, five-attempt limits, reset cookies, credentials and sessions were not rewritten.

## Exact startup

Backend, in a private PowerShell terminal:

```powershell
Set-Location E:\zaylope\backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\start-local-auth.ps1 -SyntheticAccounts
```

The helper requires explicit `-SyntheticAccounts` acknowledgement and reuses `start-backend.cmd`; it prompts securely for the **original bank encryption key** if not already configured, then the existing launcher prompts for the MySQL password and a stable OTP HMAC secret (at least 32 bytes; reuse it across restarts). Do not paste secrets into chat, source, command arguments or reports. Do not replace the original bank key. The helper changes only process environment and restores it when the backend exits. Mock delivery and console capture remain disabled by default, including the normal dev profile; this helper explicitly enables them for the authorized local run.

Its exact database URL is:

```text
jdbc:mysql://127.0.0.1:3306/zaylope?allowPublicKeyRetrieval=true&sslMode=DISABLED&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true
```

Database: **zaylope**, port 3306. Username: existing Process/User `DB_USERNAME`, or the existing launcher's `root` fallback. Password: private prompt. `SPRING_FLYWAY_ENABLED=false`; existing `ddl-auto=none` is unchanged. No database/table creation is performed by this helper. Local HTTP uses non-Secure cookies; this mode is forbidden in production/staging and must never be exposed through a tunnel/public proxy.

Frontend, in another terminal:

```powershell
Set-Location E:\zaylope\frontend
$env:VITE_API_BASE_URL='http://localhost:8080/api/v1'
$env:VITE_ENABLE_PASSWORD_CREATION='true'
$env:VITE_ENABLE_PASSWORD_LOGIN='true'
$env:VITE_ENABLE_PASSWORD_RECOVERY='true'
npm run dev -- --host localhost --port 5173 --strictPort
```

Open `http://localhost:5173`. The backend binds to `127.0.0.1:8080`. If port 8080 is already occupied, do not terminate another process automatically: use `start-local-auth.ps1 -SyntheticAccounts -Port 8081` and change the frontend API base to port 8081 before restarting Vite. This changes no database.

## Mock OTP retrieval

Request a code from registration, OTP login or forgot password. In the **backend's private terminal**, find the newest `LOCAL DEV MOCK OTP` entry matching the channel, purpose and masked recipient. Enter its six-digit code before `expiresAt`. Use the latest issuance after resend; login/registration codes cannot authorize password reset. Do not copy terminal output into chat/shared logs. Codes are mock local captures, not delivered email/SMS. No public OTP-reading API was added.

Codes are random and expiring. Five incorrect attempts lock an issuance; resend retains its independent cooldown and durable limits. An unverified login identifier may send normal login proof to an already trusted contact under existing rules; recovery requires the entered contact itself to be verified. Unknown/ineligible recovery requests remain generic and produce no usable code. Recovery is available only after a password exists; otherwise use trusted OTP/Google and the existing optional creation flow.

## Evidence and pending complete-flow check

Command actually run from `E:/zaylope/backend`:

```powershell
.\mvnw.cmd -o '-Dtest=VerificationDeliveryConfigurationTest,DevelopmentOtpDeliveryTest,AuthenticationFoundationTest' test
```

Result: **24 tests, zero failures/errors/skips**. Evidence: `E:/zaylope/backend/target/local-otp-restoration-tests.log` and selected Surefire reports. Tests use context runners/mocked repositories and in-memory OTP capture, with **no database creation/connection**. They verify the new main-DB opt-in, remote/non-loopback rejection, production/staging rejection, capture/retrieval/expiry behavior, trusted-contact login rules, five-attempt behavior, enabled recovery capture and refusal of silent recovery sinks. The recovery test confirms no normal session is issued by recovery verification.

Existing actual HTTP evidence: `E:/zaylope/docs/audits/auth-account-phase5-http.json`; detailed boundaries in `auth-account-phase5.md`. Those isolated tests confirmed reset → old password rejected → new password accepted, session revocation, authenticated change and purpose/replay/concurrency protection. Registration/normal OTP evidence is in the existing authentication reports. No new claim is made that all six flows were rerun together on main.

After supplying the original bank key, the pending main-application smoke check is: register one synthetic local account without a password → verify email or mobile using console capture → OTP login → optional password creation → logout/password login → forgot/recovery OTP/reset → old password rejected/new password accepted → authenticated current-password change → old password rejected/new password accepted. No payment or existing applicant/bank/member record should be changed for this check. Password breach screening remains real/fail-closed and requires provider connectivity. Security email delivery is not faked in mock mode; notices can be recorded unavailable.

## Files changed in this follow-up

- `E:/zaylope/backend/src/main/java/com/zaylope/registration/config/VerificationDeliveryConfiguration.java`: explicit loopback/main opt-in guard.
- `E:/zaylope/backend/src/main/resources/application.properties`: default-off local mock flag.
- `E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantAuthChallengeService.java`: allow explicitly enabled development capture for recovery.
- `E:/zaylope/backend/src/main/java/com/zaylope/registration/verification/DevelopmentOtpDelivery.java`: accurate local mock console label/comment.
- `E:/zaylope/backend/src/test/java/com/zaylope/registration/config/VerificationDeliveryConfigurationTest.java`, `E:/zaylope/backend/src/test/java/com/zaylope/registration/auth/AuthenticationFoundationTest.java`: targeted regression assertions.
- `E:/zaylope/backend/start-local-auth.ps1`: process-local startup helper, original key prompt, fixed main database and migrations disabled.
- This report. The helper was syntax-checked; full application execution remains blocked by the missing original bank key.

Stopped before Phase 6. Remaining action: supply the existing bank key privately and perform the single combined main-application smoke check above.
