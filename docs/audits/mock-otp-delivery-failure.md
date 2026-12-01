# Local OTP delivery failure — targeted runtime investigation

28 November 2026. No Phase 6 work, new database/schema, bank key replacement or changes to password/payment/membership/dashboard logic.

## Identified failure

The failed process's existing runtime audit (captured 11:43:11 UTC) reported:

- `otpDeliveryMode=PROVIDER_OR_UNCONFIGURED`;
- mobile adapter: `VerificationDeliveryConfiguration`'s unconfigured lambda;
- email adapter: `SmtpEmailOtpDelivery`.

With effective `app.verification.mock-delivery=false`, Spring correctly selected the non-mock fallback. `unconfiguredMobileOtpDelivery().sendCode(...)` throws **`VerificationDeliveryUnavailableException`** because no SMS provider exists. `LoginOtpDeliveryDispatcher` caught it, invalidated the issuance and emitted only the generic warning, hiding the selected adapter and underlying exception. No usable code reached DevelopmentOtpDelivery, so no mock console line could appear.

The real fallback bean's exception was reproduced with the actual configuration bean (not a mocked delivery implementation). The previous audit cannot establish which shell launched the old process; it establishes the effective mode/selected adapters. Do not infer that changing a file or DevTools restart changes an existing process's inherited environment.

The later/current audit reports `LOCAL_MOCK` and `DevelopmentOtpDelivery` for **both** interfaces. The running `http://localhost:8080/actuator/health` also returned **UP** through an actual HTTP request. Full backend startup is therefore now observed; the earlier missing-bank-key startup limitation no longer describes the user-started process.

## Minimal changes

- `E:/zaylope/backend/start-local-auth.ps1` now pins the canonical `APP_VERIFICATION_MOCK_DELIVERY=true` as well as the existing placeholder variable. This overrides an inherited canonical false value and makes the intended adapter selection explicit. Restart the process through this helper to apply environment changes. No global environment change is made.
- `E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/LoginOtpDeliveryDispatcher.java` records adapter class and mock status on accepted delivery. On failure it records channel, adapter class, exception/cause types and first application source location. Exception messages, request payloads, contacts, OTPs and credentials are excluded from these diagnostics. Existing guarded local OTP console output is unchanged.
- `E:/zaylope/backend/src/test/java/com/zaylope/registration/auth/LoginOtpDeliveryDispatcherTest.java` reproduces the real fallback exception and checks diagnostic redaction.
- `E:/zaylope/backend/src/test/java/com/zaylope/registration/auth/MockOtpRuntimeInspectionTest.java` performs explicitly enabled read-only inspection of clearly synthetic accounts. It excludes paid/member records and prints only counts. No contact list is published.
- `E:/zaylope/backend/verify-local-otp-runtime.ps1` sends actual HTTP requests to the running backend, takes console codes through private SecureString prompts and saves redacted status evidence. It changes no application authentication implementation or schema.

## Completed checks

`LoginOtpDeliveryDispatcherTest,VerificationDeliveryConfigurationTest`: **19 passed**, zero failures/errors/skips. The configuration checks retain local/synthetic/loopback restrictions and production/staging rejection. The new dispatcher case reproduces `VerificationDeliveryUnavailableException` from the real fallback and proves that source/type diagnostics omit supplied secret/contact payloads. This is supporting diagnostic regression evidence, not a substitute for live OTP verification.

Read-only synthetic-account inspection found one reserved example-domain, unpaid/nonmember account, but neither contact was independently verified. That account cannot safely exercise login OTP delivery. No real customer account was selected, no contacts were marked verified, and no new applicant was inserted.

## Pending live code-entry evidence

Live mobile/email success is **not yet claimed**. Codes are visible in the user's private backend terminal, and no OTP-reading endpoint is added. A verified synthetic account must be identified by its operator before normal login OTP requests can produce usable proof.

After restarting the backend with the small launcher update if needed:

```powershell
Set-Location E:\zaylope\backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\start-local-auth.ps1 -SyntheticAccounts
```

In another private terminal, while that process remains running:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File E:\zaylope\backend\verify-local-otp-runtime.ps1 -SyntheticAccounts
```

Enter existing **verified synthetic** identifiers and the matching console codes privately, never in chat. The verifier tests each requested channel's independent verification flag, invalid-code rejection, correct-code authentication and consumed-code replay, then logs out only its own test session. It writes `E:/zaylope/backend/target/mock-otp-live-verification.json` with statuses/public challenge references only—no contact details, OTPs, passwords, cookies or keys. A two-channel `complete=true` result is required before declaring live verification complete.

Normal flows preserve existing hashing, random generation, expiration, resend cooldown, five-attempt limits and single-use enforcement. No OTP or contact-verification bypass is introduced to compensate for an unverified test account.
