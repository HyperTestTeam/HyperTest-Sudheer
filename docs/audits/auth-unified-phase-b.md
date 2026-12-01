# Unified authentication — Phase B delivery

28 November 2026. Approved Phase A implemented in the existing React application. No production backend authentication logic, application schema, encryption keys, customer records, gateway integration or Phase 6 functionality changed. No commit or push.

## Implemented

- Credential-only 472px shell, 32px desktop / 20px mobile side padding, existing pastel background, brand, Manrope/Inter declarations and green tokens. Registration/payment retain their original card variants.
- Login method selection before OTP issuance, official Google component retained and positioned after the form, aligned buttons, compact spacing, readable placeholders and right-edge 44px password visibility controls.
- **Verify & Sign In** and **Verify & Create Password** both POST to the existing OTP verification API. Invalid/unconfirmed responses cannot navigate or reveal password status. Sign In goes directly through the membership resolver; Create goes through private authenticated password eligibility. Configured/restricted accounts do not receive an enabled creation form.
- **Skip for now** makes no password POST. It clears typed passwords and suppresses automatic setup in the current tab's browser login session, including refresh. Successful logout, fresh OTP/password/Google authentication and unauthorized responses clear the presentation preference. Explicit setup remains available after Skip and still checks backend eligibility. This preference is not an authorization signal, permanent preference or cross-device setting.
- Shared password creation/reset/change guidance is concise; meter/repeated technical text removed. Passwords retain 15–128 Unicode-codepoint/NFC validation and backend Argon2id/screening/rate limits. Independent show/hide, placeholders, password-manager autocomplete, paste and Caps Lock feedback remain supported.
- Existing native dialog and success wrapper reused for password creation, login, OTP verification, recovery and change. Backend-confirmed success only; 1300ms continuation, manual Continue, focus containment and reduced motion retained.
- Explicit titles for create, forgot, recovery verification, reset and change routes. No valid credential route falls through to the 404 title.
- Recovery remains purpose-bound, short-lived and single-use; reset does not sign the user in. Membership/payment/affiliate destinations still come from the existing resolver.

## Executed verification

| Check | Actual result |
|---|---|
| Authentication/OTP/session/registration selected backend tests | 83 passed |
| Google controller/token and payment/Razorpay regressions | 28 passed; mocked providers, no transactions |
| Contact verification/controller/trust state/abuse guard | 28 passed |
| Existing real HTTP/MySQL recovery regression suite | 14 passed, including invalid/five-attempt/cooldown, expiry, replay, cross-purpose, races, rollback and session revocation |
| New Chromium → real HTTP → isolated MySQL test | 1 JUnit test passed, with 7 browser workflow groups |
| **Backend total** | **154 passed**, no failures/errors/skips in these executed selections |
| Frontend Node tests | 21 named tests passed (11 validation, 6 login validation, 4 affiliate routing/validation), plus password policy, feature gate and setup-preference assertion suites |
| Credential browser regressions | 45 groups passed: creation 15, password login 15, recovery/reset/change 15 |
| Authentication foundation browser regressions | 9 groups passed, including logout, consumed challenge cleanup and membership routing |
| New unified browser checks | 7 groups passed; 50 application layouts across ten widths, right-edge 44px eyes, keyboard, explicit vs automatic setup, both OTP actions and private-status ordering |
| Automated accessibility | Axe WCAG A/AA scan of Create Password main content: zero violations; native modal focus and keyboard behavior covered by credential regressions |
| Lint | Passed, zero warnings |
| Production build | Passed; default production feature gates preserved |

The fixture-based UI checks use the actual built React code with intercepted API responses. They are distinct from the real HTTP browser test below. They are not substitutes for live-provider verification or a complete manual accessibility audit.

### Real HTTP browser evidence

[Redacted request/status evidence](phase-b-http/results.json) records actual Chromium form submissions through loopback Tomcat, existing production controllers/services/session filter and an isolated MySQL fixture:

- Random mobile login OTP verified: `POST /auth/login/otp/verify` **200**.
- Private setup eligibility: `GET /applicants/me/password/status` **200**; Skip follows the backend payment-onboarding destination without credential creation.
- Password creation **201**; change **200**; old password login **401**; changed password login **200**.
- Random email recovery OTP verified **200**; private reset authorization status **200**; reset confirmation **200**; reset password login **200**.

The existing synthetic fixture delegates delivery to the **actual DevelopmentOtpDelivery console adapter**. [Console evidence](phase-b-http/console-evidence.json) confirms one mobile and one email line; generated values are redacted from published evidence. Codes travel to the browser over private process stdin, never through a public retrieval endpoint, URL, browser storage or screenshot. The test preissues real challenges and loads their untrusted public metadata into the UI; the backend still validates the actual random code, purpose, expiry, ownership and single use. Provider mocks delegate to the console adapter; this does not claim a full production Spring Boot configuration smoke test.

The full 14-case [backend HTTP evidence](phase-b-http/backend-regression.json) separately verifies revocation/replay/security failures. No real SMS, email, Google authorization or Razorpay payment was performed.

### Layout and screenshots

- **Create Password at 1366×768:** document height **768px**, complete normal form visible, no horizontal overflow.
- Widths checked: **320, 375, 390, 430, 768, 1024, 1280, 1366, 1440, 1920**. Small/error states scroll naturally. Placeholder text is measured against available input space; password eyes stay inside the right edge.
- Keyboard visibility, independent confirmation visibility, password matching, empty/invalid/loading/server-failure states and sensitive-state clearing are covered.
- Reflow checked using a 200%-equivalent CSS viewport; this is not a claim of exhaustive OS/browser zoom testing.
- [Before desktop](../previews/auth-unified-phase-a/before-create-desktop.png) → [after desktop](phase-b-screenshots/unified/create-password-1366.png).
- [Before mobile](../previews/auth-unified-phase-a/before-create-mobile.png) → [after mobile](phase-b-screenshots/unified/create-password-390.png).
- [Password login desktop](phase-b-screenshots/unified/login-1366.png), [mobile](phase-b-screenshots/unified/login-390.png).
- [Reset mobile](phase-b-screenshots/unified/reset-password-390.png), [change mobile](phase-b-screenshots/unified/change-password-390.png).
- Additional actual OTP/recovery/success screenshots and results are under `phase-b-screenshots/creation`, `login`, `recovery`, `foundation`; [unified layout results](phase-b-screenshots/unified/results.json).

Deterministic fixture rendering blocks external resources, including downloaded web fonts and Google SDK. Existing Manrope/Inter declarations remain unchanged; those captures use system fallback. The Google callback regression uses an explicitly identified SDK test double, not a live Google account.

### Bundle comparison

[Measured lazy-chunk gzip sizes](phase-b-bundle-comparison.json): compared with the existing Phase 5 credential preview, PasswordFields **1162→1024 bytes**, CreatePassword **2698→2238**, PasswordUpdatePage **2432→2320**. Login **7506→7511** and shared AuthLayout **14250→14274**. No dependency was added. This is a bundle comparison, not a network or device-performance benchmark.

## Files changed in this phase

Application frontend (existing components/services reused):

- `frontend/src/Components/Auth/AuthLayout.jsx`, `AuthLayout.css`: credential variant, responsive sizing, typography and control alignment.
- `frontend/src/Components/PublicLayout/PublicLayout.jsx`: route metadata.
- `frontend/src/Services/api.js`: clear session presentation preference on logout/new authentication/unauthorized responses.
- `frontend/src/features/auth/PasswordFields.jsx`: concise guidance, placeholders, independent visibility and Caps Lock feedback.
- `frontend/src/features/auth/PasswordSuccessDialog.jsx`: shared backend-confirmed success and recoverable navigation error display.
- **New** `frontend/src/features/auth/passwordSetupPreference.js`: optional session-only UI preference, including storage-unavailable fallback.
- `frontend/src/Pages/Login/Login.jsx`, `Login.css`: approved layout, method selection, two verified actions and shared success dialog.
- `frontend/src/Pages/CreatePassword/CreatePassword.jsx`, `CreatePassword.css`: compact optional form, skip and shared success.
- `frontend/src/Pages/PasswordRecovery/ForgotPassword.jsx`, `PasswordUpdatePage.jsx`, `PasswordRecovery.css`: shared layout, simple copy and fields.

Tests/evidence:

- Updated `frontend/qa/password-creation-check.cjs`, `password-login-check.cjs`, `password-recovery-check.cjs`, `auth-foundation-check.cjs`, `password-creation-unit.mjs` for approved labels/actions, current preview build and session cleanup.
- **New** `frontend/qa/unified-auth-check.cjs`: app layout, placeholder, privacy-ordering, preference and accessibility checks.
- **New** `frontend/qa/unified-auth-http-check.cjs`: actual browser/HTTP workflow, private stdin fixture input and redacted results.
- Updated `backend/src/test/java/com/zaylope/registration/credentials/PasswordRecoveryMySqlHttpTest.java`: explicitly enabled synthetic browser case, actual console delivery delegation, existing HTTP fixture reused. Production backend source unchanged.
- This report, JSON evidence and generated screenshots under `docs/audits/phase-b-*`. Existing QA runs also regenerated their prior default screenshot directories before output paths were moved to Phase B; use the Phase A before captures for the preserved baseline comparison.

## Database and safety

The main application remains **zaylope**. No application migration or main-schema data change occurred. Real HTTP suites used the existing isolated fixture harness: two fresh synthetic test schemas, definitions cloned from zaylope without copying customer rows. They are retained by that harness; no database was dropped/reset. These are test fixtures, not additional application databases. Original encryption keys were not read, replaced or regenerated for these tests.

Existing password feature gates remain off in normal production builds. Enabling production credentials, a full live-provider exercise and Phase 6 My Account are separate work. No schema change is required by this UI implementation.

## Run locally

Backend (unchanged authorized local launcher):

```powershell
Set-Location E:\zaylope\backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\start-local-auth.ps1 -SyntheticAccounts
```

The launcher keeps zaylope, disables automatic migrations and enables guarded loopback mock delivery. If prompted, enter the **original** BANK_ENCRYPTION_KEY privately in that terminal; never generate a substitute or put it in chat. The already running backend returned HTTP 200 from `/actuator/health` during this work. No backend restart was needed for frontend changes.

Frontend:

```powershell
Set-Location E:\zaylope\frontend
$env:VITE_ENABLE_PASSWORD_CREATION='true'
$env:VITE_ENABLE_PASSWORD_LOGIN='true'
$env:VITE_ENABLE_PASSWORD_RECOVERY='true'
$env:VITE_API_BASE_URL='http://localhost:8080/api/v1'
npm run dev -- --host localhost --port 5173 --strictPort
```

Local main-schema OTP smoke test, when an existing verified authorized synthetic account is available:

```powershell
Set-Location E:\zaylope\backend
.\verify-local-otp-runtime.ps1 -SyntheticAccounts
```

## Remaining limitations

- Successful OTP/password/recovery browser evidence is against isolated synthetic MySQL and real HTTP controllers, **not existing main-schema accounts**. No verified authorized synthetic main-schema account has been identified for an equivalent local application smoke test; real customers were not used.
- Live Google provider authorization and real SMS/email gateways are not verified here; existing regressions pass. Real gateways remain deferred by request.
- Skip preference is session/tab presentation state, not permanent/cross-device storage. Explicit setup still works. No unimplemented My Account link is advertised.
- Automated accessibility and layout evidence covers the reported cases; downloaded font metrics, real mobile keyboards, assistive technology and exhaustive browser zoom need manual/device checks before production release.
- Password credential routes remain behind their existing development/test preview gates. Eight-character passwords and mandatory MFA remain deferred. Phase 6 was not started.
