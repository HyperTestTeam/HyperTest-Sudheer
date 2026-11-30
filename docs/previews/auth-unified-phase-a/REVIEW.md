# ZayloPe authentication — Phase A review

28 November 2026. **Proposal only, awaiting visual approval.** No application source, database, records, encryption keys, gateway configuration or Phase 6 functionality changed during this phase. Existing dirty work is preserved.

## Review artifacts

- Open [interactive design preview](index.html). The selector presents 15 states; method tabs and individual password visibility controls work for design review. Form actions send no requests.
- [Desktop board](desktop-board.html) / [desktop PNG](desktop-board.png).
- [Mobile board](mobile-board.html) / [mobile PNG](mobile-board.png).
- Representative [desktop Create Password](desktop-create.png), [mobile password login](mobile-login-password.png).
- Actual existing preview captures: [desktop before](before-create-desktop.png), [mobile before](before-create-mobile.png). These use the existing credential-preview build and API fixtures, not a real applicant session.
- [Browser measurements](layout-evidence.json); reproducible capture script: `capture.cjs` (uses installed Playwright and Chrome, no dependency additions).

Only four ExtraPe screenshots arrived, despite the documents referring to seven screenshots. They establish visible actions and layouts; they do not prove ExtraPe backend behavior, policy or accessibility. Their large whitespace and scrolling are not carried into this design. No competitor artwork, brand or personal data is reused.

## Confirmed findings and minimum changes

| Finding and source | Cause / effect | Proposed correction |
|---|---|---|
| `frontend/src/Components/Auth/AuthLayout.jsx:10`, `AuthLayout.css:131,144` | Compact card is 560px with padding up to 48px. Existing Create Password preview measures **560×777px**, document **998px** tall at **1366×768**. | Credential-screen variant at 472px with 32px desktop / 20px mobile padding. Preserve registration/payment sizing. |
| `frontend/src/Pages/CreatePassword/CreatePassword.css:4–5`; `frontend/src/Pages/Register/components/FormControls.css:232` | Creation adds 88px input padding and shifts a relative suffix 34px left within an existing flex layout. This wastes input space and misaligns eyes. Recovery already overrides this locally. | Fix within existing password control layout, remove conflicting overrides after checking all consumers. Keep independent 44px eyes; no replacement form framework. |
| `frontend/src/features/auth/PasswordFields.jsx:16–29` | No placeholders; repeated 15–128/Unicode/composition/breach instructions, meter plus length copy. Meter is labelled length feedback, not a measured strength estimate. | Add meaningful placeholders, concise 15-character guidance, matching/error text and Caps Lock warning; remove meter/redundant copy. Retain paste, autocomplete, NFC/codepoint behavior and backend validation. |
| `frontend/src/Components/PublicLayout/PublicLayout.jsx:27–38` | Metadata lacks create/forgot/verify/reset/change routes. Browser confirms **Page not found \| ZayloPe** on Create Password. | Add explicit metadata for every existing credential route, retaining real 404 handling. |
| `frontend/src/Pages/Login/Login.jsx:218`; `frontend/src/Pages/CreatePassword/CreatePassword.jsx:42` | Trusted OTP/Google auth enters setup route, which privately checks password status and redirects existing credentials. No approved persistent skip reminder policy exists. | Keep private eligibility checks; implement explicit verified-OTP action intent and approved prompt deferral. Never return password status publicly. |
| `frontend/src/Pages/CreatePassword/CreatePassword.jsx:72` and `frontend/src/features/auth/PasswordSuccessDialog.jsx` | Creation has its own 1300ms continuation while recovery already shares a success wrapper. | Consolidate presentation/timer into the existing wrapper; backend-confirmed success only, manual Continue and reduced motion. |
| Existing Phase 3–5 route feature gates | Password routes remain explicitly enabled previews; improving visuals does not enable production rollout. | Preserve feature gates and report them as a deployment prerequisite. |

The existing `AuthLayout`, `AuthBackground`, `BrandLogo`, `AuthInput`/FormControls, loading buttons, `PasswordFields`, logical `OtpInput`, native `Dialog`, `PasswordSuccessDialog`, API client and `resolvePostAuthRoute` are the reuse points. Suggested responsibilities in the request are not a mandate to create duplicate components.

## Design decisions

472px card; 24px corners; 32px desktop / 20px mobile side padding; 28px desktop / 26px mobile heading; 16px inputs; 52px controls; 50px primary/secondary buttons; 16px form gaps; 44px minimum interactive targets. Reuse forest `#083D31`, emerald `#008F63`, existing pastel gradient, brand mark, Manrope/Inter font declarations and existing darker control-border token for perceivable input boundaries.

Screens include OTP/password login, login verification, optional creation, forgot, recovery verification, reset, change, creation/reset success, expired session/reset authorization, mismatch and expired code. Success copy will vary for login, OTP verification and change while using the same component. Generic destination wording avoids account enumeration. The two verification actions share OTP verification first; only authenticated backend status can permit creation. Existing-password users continue to their authorized destination.

Google areas are explicitly schematic placeholders in this approval artifact, not replacement buttons or an operational sign-in claim. Implementation retains the current official GIS rendering. The standalone preview declares the project's font families; deterministic screenshots disable external font requests and show system fallback. Exact downloaded-font metrics must be checked during implementation.

Normal proposed Create Password fits 1366×768 with document height **768px**; natural flow remains scrollable for smaller screens and additional messages. Prototype measurements show no horizontal overflow at 320, 375, 390, 430, 768, 1024, 1280, 1366, 1440 and 1920px. These are mockup layout measurements, **not** application acceptance/accessibility certification.

## Research and security decisions

- [NIST SP 800-63B-4](https://pages.nist.gov/800-63-4/sp800-63b/authenticators/) requires at least 15 characters for standalone passwords; eight is permitted only when passwords are used as part of MFA. Retain the existing **15–128 Unicode codepoint** policy, Argon2id, screening and abuse limits. Optional OTP alongside password is not mandatory MFA. Email out-of-band authentication is not an approved substitute; local mock OTP is development tooling. Eight-character production credentials remain deferred until an appropriate mandatory MFA design is separately approved and implemented.
- [GOV.UK password input](https://design-system.service.gov.uk/components/password-input/) supports visible labels, show/hide controls and password autocomplete. Reuse these behaviors, with independent eyes and accessible labels.
- [OWASP authentication guidance](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html) supports generic authentication/recovery failures, password managers and paste. Preserve public response privacy, server-controlled throttling and current verified-contact ownership checks.
- [WCAG 2.2 accessible authentication](https://www.w3.org/WAI/WCAG22/Understanding/accessible-authentication-minimum.html) identifies password manager and copy/paste support as assistance mechanisms. Retain one logical OTP input, full-code paste/autofill, associated errors, visible focus, status announcements and reduced motion. The product's 44px targets are stricter than WCAG 2.2 AA's general 24px target minimum; do not confuse the two.
- [Google GIS button documentation](https://developers.google.com/identity/gsi/web/guides/display-button) specifies official rendering/customization. Preserve the existing integration and conditional availability; no custom simulated Google authentication.

**Approval decisions:** approve this visual direction and proposed two-action OTP screen; retain 15 characters. Recommended reminder policy: suppress automatic setup prompts for the remainder of the current browser login session after Skip, including refresh; clear on logout/account switch. This is a presentation preference, never authorization. Cross-device/permanent suppression needs an independently approved server preference requirement. My Account creation entry remains deferred to Phase 6; do not promise it in current copy. Change-password success should use the existing backend-authorized destination until account security exists.

## Preserved workflow

```mermaid
flowchart TD
  Register[Password-free registration] --> Contact[Verify either eligible contact]
  Login[Mobile/email sign-in] --> Method{Chosen method}
  Method -->|OTP| OTP[Request and verify login OTP]
  Method -->|Password| Password[Verify password and verified-contact ownership]
  Login --> Google[Existing Google authentication]
  OTP --> Intent{Verified action intent}
  Intent -->|Create password| Status[Private password eligibility check]
  Intent -->|Sign in| Destination[Backend membership destination resolver]
  Google --> Status
  Status -->|Eligible, no password| Create[Optional password setup]
  Status -->|Already configured or skip deferred| Destination
  Create -->|Confirmed save or Skip| Destination
  Password --> Destination
  Contact --> Destination
  Destination -->|Eligible active member| Dashboard[Affiliate dashboard]
  Destination -->|Incomplete| Resume[Existing verification/payment/status step]
  Destination -->|Restricted| Restricted[Existing restricted/support state]
  Forgot[Forgot password] --> Recovery[Recovery-purpose OTP proof]
  Recovery --> Grant[Short-lived single-use reset authorization; no login session]
  Grant --> Reset[Backend-confirmed password reset; revoke sessions]
  Reset --> NormalLogin[Success then normal login]
  Authenticated[Authenticated recent session] --> Current[Verify current password]
  Current --> Change[Validate and change; rotate/revoke sessions]
  Change --> Destination
```

## Evidence boundaries and implementation sequence

Reuse existing Phase 1–5 reports instead of repeating architecture audits: `docs/audits/auth-account-phase5-tests.json` records **214 backend tests** with no failures/errors/skips and **54 browser groups**. These are prior results, not new runs. The prior HTTP fixture covers recovery/password acceptance against isolated test data, not a fresh main-database test.

`docs/audits/mock-otp-delivery-failure.md` records the adapter-selection root cause and fix, backend UP / both adapters LOCAL_MOCK, plus 19 targeted tests. It explicitly leaves live mobile/email console-code acceptance pending: read-only inspection found no existing verified synthetic contact suitable for safe login tests. This design phase does not silently mark that verification complete.

After approval:

1. **Shared UI:** targeted credential shell, shared password fields, success wrapper and route titles. Verify creation/reset/change, eye geometry, placeholders, keyboard, 200% zoom, reduced motion and natural errors at all requested viewport sizes. Preserve registration/payment shell sizes.
2. **Integration:** explicit OTP intent, session-scoped skip policy, stale-request handling and consistent friendly errors. Reuse existing APIs, private eligibility and member destination resolver. No new database table/migration is currently required.
3. **Validation:** run changed frontend unit harnesses (no `npm test` script exists), lint and production build; affected credential/OTP/session backend tests with isolated fixture setup inspected first. Test both action branches, existing-password redirect, refresh/logout/account switch, failed saves/no success, duplicate requests, expiry/replay/cross-purpose limits, session revocation and membership navigation. Reuse completed unaffected tests; broaden only for shared/security changes.
4. **Live smoke evidence:** authorized synthetic mobile/email, actual console codes entered privately, real HTTP OTP/password/recovery/reset/change and old/new-password behavior. Never modify real users or perform payments. Google requires configured client credentials; Razorpay regression uses existing fixtures, no transaction.
5. **Delivery:** application before/after captures, actual results, performance comparison and remaining deployment/infrastructure limits. Stop before Phase 6.

Only this preview directory was created in Phase A: HTML mockup, capture script, review document, measurement JSON, 28 proposed screen PNGs, two baseline PNGs and two HTML/PNG boards. No production implementation, full regression rerun, database operation, commit or push occurred.
