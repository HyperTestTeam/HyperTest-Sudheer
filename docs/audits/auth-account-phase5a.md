# Phase 5A — OTP Delivery & Runtime Integration

## 1. Verified Windows Runtime & Phase 5 Test Results
Executed directly from Windows PowerShell (`BUILD SUCCESS` on all 4 runs):
- **ApplicantLoginControllerTest**: **8/8 passed** (0 failures, 0 errors, 0 skipped)
- **DevelopmentOtpDeliveryTest**: **4/4 passed** (0 failures, 0 errors, 0 skipped, 4.821s)
- **Remaining OTP delivery, config & security tests**: **10/10 passed** (0 failures, 0 errors, 0 skipped)
- **Password controller, creation, login & recovery tests**: **27/27 passed** (0 failures, 0 errors, 0 skipped)
- **Session & security regression tests**: **25/25 passed** (0 failures, 0 errors, 0 skipped)
- **Total Targeted Backend Tests**: **74/74 passed**
- **Spring Boot**: `4.1.2` started on port `8080`, **MySQL** `8.0.43` connected, main `zaylope` schema at **V15** (V14 & V15 applied cleanly)
- **Frontend**: `npm run lint` (`oxlint`: **0 warnings, 0 errors** across 195 files), `node --test src/utils/validation.test.mjs` (**11/11 passed**), `npm run build` (**built in 1.48s**)

## 2. Isolated MySQL Integration Test Verification
Inspected all 5 integration test classes — none modify or copy data from the main `zaylope` schema:
1. **`PasswordCreationMySqlTest`** (`PHASE3_MYSQL_TEST=true`): Opens `DB_URL` (`zaylope`) read-only, creates random `zaylope_phase3_test_<12-hex>`, clones DDL only (`CREATE TABLE LIKE`), applies `V14` & `V15`, binds `EntityManager` (`hbm2ddl.auto=none`, `UTC`) strictly to the isolated schema.
2. **`PasswordLoginMySqlHttpTest`** (`PHASE4_MYSQL_TEST=true`): Clones into `zaylope_phase4_test_<12-hex>` with test-only HMAC key (`fixture-only-hmac-key-with-at-least-32-bytes`) and embedded loopback Tomcat (`127.0.0.1:0`).
3. **`PasswordRecoveryMySqlHttpTest`** (`PHASE5_MYSQL_TEST=true`): Clones into `zaylope_phase5_test_<12-hex>`; verifies HttpOnly `ZAYLOPE_PASSWORD_RESET` cookie authorization, password reset & change, session revocation (`Max-Age=0`), old password rejection (`401`), OTP/grant replay rejection (`400`/`401`), concurrent confirm/login race safety, and transaction rollback preservation of credentials.
4. **`AuthenticationFoundationMySqlTest`** (`PHASE2_MYSQL_TEST=true`): Clones into `zaylope_phase2_test_<12-hex>` (DDL only, zero copied rows).
5. **`OtpMySqlIntegrationTest`** (`OTP_MYSQL_TEST=true`): Hardcoded to `jdbc:mysql://127.0.0.1:3308/zaylope_otp_test` via `OTP_TEST_DB_PASSWORD` (completely independent of `DB_URL`).

## 3. Windows PowerShell Commands for Remaining MySQL Integration & Full Suite
Run directly in Windows PowerShell from `E:\zaylope\backend`:
```powershell
# 1. Re-verify enhanced DevelopmentOtpDeliveryTest
.\mvnw.cmd "-Dtest=DevelopmentOtpDeliveryTest" test

# 2. Isolated MySQL Integration Tests (Phases 2–5; clones DDL only from zaylope into temp schemas)
$env:DB_URL = "jdbc:mysql://localhost:3306/zaylope?allowPublicKeyRetrieval=true&sslMode=DISABLED"
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = "<mysql_password>"
$env:PHASE2_MYSQL_TEST = "true"
$env:PHASE3_MYSQL_TEST = "true"
$env:PHASE4_MYSQL_TEST = "true"
$env:PHASE5_MYSQL_TEST = "true"
.\mvnw.cmd "-Dtest=AuthenticationFoundationMySqlTest,PasswordCreationMySqlTest,PasswordLoginMySqlHttpTest,PasswordRecoveryMySqlHttpTest" test

# 3. Dedicated OTP MySQL Integration Test (requires MySQL instance on port 3308 with zaylope_otp_test)
$env:OTP_MYSQL_TEST = "true"
$env:OTP_TEST_DB_PASSWORD = "<otp_test_mysql_password>"
.\mvnw.cmd "-Dtest=OtpMySqlIntegrationTest" test

# 4. Complete Backend Regression Suite
.\mvnw.cmd test
```

## 4. Coordinated Local Browser Testing Procedure (Dev Only)
1. **Start Isolated Backend** (against `zaylope_auth_test`, with optional password flags enabled for local testing):
   ```powershell
   cd E:\zaylope\backend
   $env:SPRING_PROFILES_ACTIVE = "dev"
   $env:DB_URL = "jdbc:mysql://localhost:3306/zaylope_auth_test?allowPublicKeyRetrieval=true&sslMode=DISABLED"
   $env:DB_USERNAME = "<isolated_test_user>"
   $env:DB_PASSWORD = "<isolated_test_password>"
   $env:BANK_ENCRYPTION_KEY = "<test_only_32byte_base64_key>"
   $env:OTP_HASH_KEY = "<test_only_32byte_secret>"
   $env:OTP_MOCK_DELIVERY = "true"
   $env:PASSWORD_CREATION_ENABLED = "true"
   $env:PASSWORD_LOGIN_ENABLED = "true"
   $env:PASSWORD_RECOVERY_ENABLED = "true"
   .\mvnw.cmd spring-boot:run
   ```
2. **Start Coordinated Frontend**:
   ```powershell
   cd E:\zaylope\frontend
   $env:VITE_ENABLE_PASSWORD_CREATION = "true"
   $env:VITE_ENABLE_PASSWORD_LOGIN = "true"
   $env:VITE_ENABLE_PASSWORD_RECOVERY = "true"
   npm run dev
   ```
3. **Secure Local OTP Retrieval**:
   - Inspect `DevelopmentOtpDelivery.peekLatestForTesting(destination)` via an IDE debugger breakpoint or isolated test runner (no public HTTP endpoint or log exposes plaintext OTPs).
   - For real email OTP testing, supply `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, and `APP_MAIL_FROM` with `OTP_MOCK_DELIVERY=false`.
