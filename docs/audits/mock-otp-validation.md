# Local mock OTP implementation and validation

28 November 2026. This follow-up reuses the existing `DevelopmentOtpDelivery`, `MobileOtpDelivery`, `EmailOtpDelivery`, OTP services and startup scripts. No provider integration, new database, schema migration, existing record update, encryption-key change, commit or push was performed. No Phase 6 work began.

## Changes

- Fixed the dev profile's previous default-on mock setting: `OTP_MOCK_DELIVERY` now defaults **false**. Console capture remains default false.
- Main `zaylope` console mode now additionally requires explicit synthetic-account acknowledgement. The startup helper requires `-SyntheticAccounts` and sets `OTP_MOCK_SYNTHETIC_ACCOUNTS=true` only for its child run. Use synthetic contacts exclusively.
- Console mode requires loopback server binding, loopback MySQL, explicit dev/test profile and mock/console opt-ins. Production, staging, remote databases and public binding are rejected. Test-schema checks now parse the actual JDBC host/schema; a `_test` string in a remote URL/query cannot authorize console display.
- The existing adapter prints the actual random six-digit OTP, purpose, masked recipient and authoritative expiry. Contact-verification dispatch now passes the persisted expiry to the same adapter. No fixed code, verification bypass, OTP-reading HTTP endpoint or frontend change was added.
- Registration/contact verification, login and password recovery retain the same hashing, single-use, expiry, wrong-attempt and resend logic. The prior local-recovery fix allows explicitly enabled development capture while refusing silent mock recovery sinks.
- Mobile/email delivery interfaces are unchanged. Future providers can replace their configured beans with mock mode disabled; controllers, authentication logic, schema and UI stay unchanged.

## Exact PowerShell startup

```powershell
Set-Location E:\zaylope\backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\start-local-auth.ps1 -SyntheticAccounts
```

The helper pins the existing database:

```text
jdbc:mysql://127.0.0.1:3306/zaylope?allowPublicKeyRetrieval=true&sslMode=DISABLED&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true
```

It binds `127.0.0.1:8080`, selects `dev`, disables Flyway for this run, retains `ddl-auto=none`, enables mobile/email mock delivery and console capture, and enables the coordinated password previews. Environment changes are process-local and restored afterward. It securely requests the original bank encryption key when unavailable, the MySQL password, and the existing/stable local OTP hashing secret. These are application/database secrets, not SMS/email gateway credentials. No new encryption key is generated. Do not expose this local server through a public proxy or tunnel.

Frontend, if needed:

```powershell
Set-Location E:\zaylope\frontend
$env:VITE_API_BASE_URL='http://localhost:8080/api/v1'
$env:VITE_ENABLE_PASSWORD_CREATION='true'
$env:VITE_ENABLE_PASSWORD_LOGIN='true'
$env:VITE_ENABLE_PASSWORD_RECOVERY='true'
npm run dev -- --host localhost --port 5173 --strictPort
```

Request registration, contact, login or recovery OTP using a synthetic account. Read the newest **`LOCAL DEV MOCK OTP`** line in the private Spring Boot terminal, matching channel/purpose/masked recipient, and enter that exact code before `expiresAt`. After resend, use the latest issuance. Do not copy codes or console output into shared reports. These are local mock captures; no email or SMS is sent.

## Actual verification

Executed from `E:/zaylope/backend`:

```powershell
.\mvnw.cmd -o '-Dmaven.compiler.useIncrementalCompilation=false' '-Dtest=VerificationDeliveryConfigurationTest,DevelopmentOtpDeliveryTest,AuthenticationFoundationTest,ApplicantVerificationServiceTest,ContactOtpDeliveryTest,LoginOtpDeliveryDispatcherTest' test
```

**51 tests passed; zero failures/errors/skips.** Build/compilation passed. Machine-readable results: `E:/zaylope/docs/audits/mock-otp-validation.json`. Raw selected run: `E:/zaylope/backend/target/mock-otp-validation.log` (local synthetic console codes may appear there; do not share it).

Verified directly:

- Spring configuration context startup with an explicitly authorized local main-DB URL, without connecting to that database or requiring SMTP/SMS credentials.
- Console messages contain the exact randomly generated mobile and email codes.
- Registration/contact verification accepts codes captured by the actual development adapter and rejects replay; existing tests cover incorrect codes, five-attempt lock, expiry and resend cooldown.
- Trusted-contact OTP login and password-recovery OTP consumption remain purpose-bound; recovery proof does not create a normal login session.
- Production/staging configuration rejects mock/console delivery; remote/non-loopback and unacknowledged main-console configurations fail.
- Startup helper PowerShell syntax passed. No database connection, creation or record update was needed for these focused tests. Completed full audits/browser suites were not repeated.

**Full backend startup on main remains unverified:** the original `BANK_ENCRYPTION_KEY` is unavailable in Process/User/Machine scope, and port 8080 was not listening when checked. The bank encryption service correctly requires that existing key. It was not replaced or bypassed. Once supplied privately through the helper, a normal application startup and single combined local smoke check can be completed. Existing Phase 5 real HTTP/MySQL evidence remains in `E:/zaylope/docs/audits/auth-account-phase5-http.json`; it is not relabeled as a main-application run.

## Files changed for this request

- `E:/zaylope/backend/src/main/resources/application-dev.properties`: mock default false.
- `E:/zaylope/backend/src/main/resources/application.properties`: default-off synthetic acknowledgement flag.
- `E:/zaylope/backend/src/main/java/com/zaylope/registration/config/VerificationDeliveryConfiguration.java`: explicit local synthetic mode and strict host/schema/binding checks.
- `E:/zaylope/backend/start-local-auth.ps1`: required synthetic-account acknowledgement.
- `E:/zaylope/backend/src/main/java/com/zaylope/registration/verification/ContactOtpDeliveryDispatcher.java`: pass authoritative expiry through the existing mock adapter.
- `E:/zaylope/backend/src/test/java/com/zaylope/registration/config/VerificationDeliveryConfigurationTest.java`: defaults and rejection/authorization checks.
- `E:/zaylope/backend/src/test/java/com/zaylope/registration/verification/DevelopmentOtpDeliveryTest.java`: actual random mobile/email console assertions.
- `E:/zaylope/backend/src/test/java/com/zaylope/registration/verification/ApplicantVerificationServiceTest.java`: actual mock-generated code acceptance and replay rejection for both channels.
- This report, its JSON evidence, and updated startup commands in `E:/zaylope/docs/audits/local-otp-restoration.md`.

Remaining blocker: provide the original bank encryption key privately for full-app startup verification. Real SMS/email delivery remains intentionally deferred. Stopped before Phase 6.
