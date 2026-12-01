# ZayloPe authentication and account architecture audit

Audit date: 28 November 2026, Asia/Kolkata. Scope: current workspace at `E:\zaylope`. This is an analysis artifact, not an implementation or deployment approval.

**Phase 2 update:** the approved foundation corrections and their implementation evidence are recorded in [auth-account-phase2.md](E:/zaylope/docs/audits/auth-account-phase2.md). The historical connectivity blocker below is resolved: existing Windows user-scoped credentials were found and a SELECT-only inspection of `zaylope` completed. F01/F04/F05 and the scoped session/login corrections have been addressed; use the Phase 2 report for current status rather than treating this original audit as a description of the corrected source.

## Executive decision

Keep the existing applicant identity, opaque cookie sessions, OTP infrastructure, Google linking flow, membership/payment services, affiliate routes and design system. Do not introduce a second users table, authentication provider, session system, dashboard or registration flow.

Block new credential/recovery functionality until the secondary-contact verification defect in F01 is corrected and tested. Registration already uses email **or** mobile verification in the active flow. Applicant passwords, password reset and a complete editable My Account are missing. The current implementation is not demonstrated production-ready.

The requested database inspection could not run: the datasource requires unavailable environment credentials. The audit preparation stopped before connection or SQL execution. The configured default target is `127.0.0.1:3306/zaylope`; that is configuration evidence, not proof of a reachable database or deployed schema. No alternative database was used. All schema descriptions below are migration/entity-derived and must be checked against read-only live metadata before implementation rollout.

No application source, configuration, encryption key, database record or migration was changed during this audit. No application startup, live payment, live OTP or Google-account operation was performed. This report is the only authored workspace artifact for this audit; selected tests wrote ordinary generated output under `backend/target`.

## Evidence and classification

“Implemented and verified” below means the stated unit/controller or browser-fixture behavior was executed successfully, not that a production deployment or provider integration was certified. “Broken” identifies a source-confirmed contract/security defect; it does not imply a live exploit was performed.

| Feature | Classification | Evidence / boundary |
|---|---|---|
| Password-free registration | Implemented and verified | Existing writer/controller regression evidence from preceding work; request/entity have no applicant password. Database persistence not live-verified here. |
| Either-contact registration verification | Implemented and verified | `Applicant.isContactVerified()` is `mobileVerified || isTrustedEmailVerified()`; active Register and PaymentCheckout use OR. Fresh verification-state/OTP tests pass. |
| Normal verified-contact OTP login | Implemented and verified | Fresh `LoginEligibilityTest`; earlier login/session regressions. Real SMS/email delivery not verified. |
| Secondary unverified identifier lookup/login | Broken | F01: alternate-channel challenge can falsely verify the entered contact. |
| OTP expiry, consumption, attempt limits, keyed hashes | Implemented and verified | Fresh OTP/login tests; real MySQL locking and durable-budget behavior not verified against current DB. |
| Real mobile OTP transport | Missing | Non-mock `MobileOtpDelivery` is an unavailable-service lambda; no concrete SMS provider adapter found. |
| Real email OTP transport | Implemented but not verified | SMTP adapter exists; configured SMTP credentials and delivery not exercised. |
| Google ID-token verification and ownership linking | Implemented and verified | Fresh verifier/controller tests pass; no live Google flow or browser-origin configuration verified. |
| Google/manual identity convergence | Partially implemented | Unique Google subject and existing-account OTP linking exist; email equivalence and abandoned-draft handling differ across paths, F04/F12. |
| Applicant sessions and membership route protection | Implemented and verified | Existing session/security tests and preceding dashboard browser fixtures; F05/F06/F10 remain. |
| Optional applicant password creation/change | Missing | No applicant credential storage or endpoints. Admin passwords are a separate domain. |
| Applicant password login | Missing | No frontend method selector/form or backend verifier for applicant passwords. |
| Forgot/reset password | Missing | `/auth/recovery/otp/*` recovers drafts/legacy email proof; it is not a password reset flow. |
| Editable My Account for established members | Partially implemented | `/affiliate/account` is membership display/receipt/support. Name/contact writes are draft-oriented and not wired to this page. |
| Bank details persistence | Partially implemented | Encrypted write/masked read exist; no active account UI, step-up or explicit consent contract; F08. |
| Razorpay verification/activation | Implemented and verified | Earlier mocked payment regressions; HMAC/capture/amount/order checks in source. No live transaction or current MySQL verification. |
| Permanent Affiliate ID | Implemented and verified | Fresh 6 ID-service tests; Kolkata daily counter and membership uniqueness in migrations. Cross-node DB allocation not verified here. |
| Daily promotional popup | Partially implemented | Earlier 15 browser-fixture groups, StrictMode and service tests passed. V14 and real MySQL contention remain unapplied/unverified. Approved at-most-once crash window remains. |
| One-time introduction popup | Implemented and verified | Earlier 30 viewport/step cases; local browser preference, intentionally distinct from server-owned daily eligibility. |
| Membership card display | Implemented and verified | Existing server-backed welcome/account screens and browser-fixture evidence. |
| Membership card download/export | Missing | Card display/copy exists; no card export handler/button found in current welcome/account path. |
| Payment receipt PDF | Implemented and verified | Existing client PDF generator/download; earlier UI evidence. F14 limits its proof, precision and name support. |
| Live schema/constraints/history/integrity | Blocked | Database credentials unavailable; read-only audit did not connect. No missing live constraint is asserted as fact. |

Fresh verification in this audit: 45 tests, zero failures/errors/skips, selected through Maven offline: `GoogleAuthControllerTest`, `GoogleTokenVerifierServiceTest`, `LoginEligibilityTest`, `OtpSecurityTest`, `ApplicantVerificationStateTest`, `AffiliateIdServiceTest`, `VerificationDeliveryConfigurationTest`, `ApplicantRegistrationStateControllerTest`, `ApplicantSessionPropertiesTest`, `LoginOtpAfterCommitDeliveryTest`. These avoid MySQL integration/application startup. Expected configuration-rejection warnings in negative tests are not runtime failures. Earlier work in this chat separately executed 86 service/controller/auth/payment regressions and frontend fixtures; those were not rerun or relabelled as fresh live verification here. Full Maven integration suite was not run because existing harnesses can drop/recreate schemas.

## 1. Current frontend route map

Source: [App.jsx](E:/zaylope/frontend/src/App.jsx:23), [authRedirect.js](E:/zaylope/frontend/src/utils/authRedirect.js:11), [navigation.js](E:/zaylope/frontend/src/features/affiliate/routes/navigation.js:2).

| Route | Current component / behavior |
|---|---|
| `/`, `/about`, `/how-it-works`, `/membership` | PublicLayout and public pages |
| `/login` | Login: OTP login, draft recovery, Google and Google-link OTP states; session restoration |
| `/register?step=1` | Register: password-free personal details / Google profile completion |
| `/register?step=2` | Register: selectable mobile/email OTP, contact edit, verification restore |
| `/register?step=3` | Register/PaymentCheckout: consent/submission, pending-order restore, checkout, payment status/recovery |
| `/register?step=4` | ApprovalStatus: activation/success/restricted/pending status; internal fourth screen |
| `/register/review`, `/review` | Redirect to `/register?step=3` |
| `/welcome` | MemberWelcomePage: independently confirms session/membership; card, referral details, receipt |
| `/dashboard` | Redirect to `/affiliate`; old Dashboard component is not routed |
| `/affiliate` | AffiliateLayout membership/session gate + AffiliatePage home; introduction and daily promotion |
| `/affiliate/account` | Existing read-only My Account membership panel, receipt and support |
| `/affiliate/store`, `converter`, `link-shortener`, `flash-deals`, `most-shared`, `top-deals`, `smart-affiliate` | Sample catalog/share previews; live affiliate tracking not connected |
| `/affiliate/earnings`, `activity`, `traffic-sources` | Explicit demonstration data, not real balances |
| `/affiliate/sale-calendar`, `marketing-tools`, `contests`, `telegram`, `instagram`, `learning`, `support`, `notifications` | Existing guides, samples, drafts, support and local notification UI |
| `/affiliate/*` | Wildcard handled within AffiliatePage; preserve current unknown-path handling |
| `/admin`, `/admin/approvals` | Separate administrator authentication/dashboard domain |
| Other public paths | Public NotFound |

There are no applicant password/forgot/reset routes. Route metadata is not an authorization boundary. AffiliateLayout checks `/auth/session`, `canAccessDashboard`, then active membership/Affiliate ID, with rechecks on navigation, focus, pageshow and each minute. Cookies are authoritative; current localStorage is introduction preference, not login authorization. SessionStorage contains sidebar position and legacy display-value cleanup; old Dashboard still reads legacy display fields.

## 2. Current backend API inventory

All paths below are relative to `/api/v1`. Controllers and exact mapping annotations were inspected. The absence of a listed password endpoint is intentional.

| Controller source | Methods / paths | Ownership / purpose |
|---|---|---|
| [ApplicantController](E:/zaylope/backend/src/main/java/com/zaylope/registration/registration/ApplicantController.java:14) | POST `/applicants/register` | Public draft creation; issues ONBOARDING capability cookie |
| [ApplicantLoginController](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantLoginController.java:96) | POST `/auth/login/otp/request`, `/verify`; POST `/auth/recovery/otp/request`, `/verify` | Public challenge flows; verification rotates session; recovery is draft/legacy-email recovery |
| Same controller | GET `/auth/session`, `/auth/me`; POST `/auth/logout`, `/auth/logout-all` | Session restoration, owner summary, current/all applicant-session revocation |
| [GoogleAuthController](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/GoogleAuthController.java:23) | POST `/auth/google`; GET `/auth/google/onboarding`; POST `/auth/google/complete-profile`, `/link/send-otp`, `/link/verify`, `/cancel` | Verified Google token and short-lived server onboarding cookie; ownership linking |
| [ApplicantVerificationController](E:/zaylope/backend/src/main/java/com/zaylope/registration/verification/ApplicantVerificationController.java:19) | GET `/applicants/me/verification/status`; POST `/switch`; POST `/mobile/send`, `/mobile/verify`, `/email/send`, `/email/verify`; PUT `/mobile`, `/email` | Applicant-scoped draft contact verification/change; promotion to AUTHENTICATED scope |
| [ApplicantRegistrationStateController](E:/zaylope/backend/src/main/java/com/zaylope/registration/registration/ApplicantRegistrationStateController.java:18) | GET `/applicants/me/registration`; PUT `/applicants/me/registration/profile` | Masked registration state; draft full-name update |
| [ApplicantSubmissionController](E:/zaylope/backend/src/main/java/com/zaylope/registration/registration/ApplicantSubmissionController.java:13) | POST `/applicants/me/submit` | Verified contact, personal details, consent and submission |
| [ApplicantBankDetailsController](E:/zaylope/backend/src/main/java/com/zaylope/registration/applicant/ApplicantBankDetailsController.java:20) | GET/PUT `/applicants/me/bank-details` | Applicant-owned encrypted bank record; currently requires mobile verification |
| [ApplicantDocumentController](E:/zaylope/backend/src/main/java/com/zaylope/registration/document/ApplicantDocumentController.java:23) | GET `/applicants/me/documents/policy`, GET base, PUT `/{documentType}`, DELETE `/{documentId}`, GET `/{documentId}/content` | Existing private document/policy service; preserve |
| [ApplicantPaymentController](E:/zaylope/backend/src/main/java/com/zaylope/registration/payment/ApplicantPaymentController.java:18) | POST `/applicants/me/payments/create-order`, `/verify`; GET `/status` | Server order/capture verification and payment status |
| [ApplicantMembershipController](E:/zaylope/backend/src/main/java/com/zaylope/registration/affiliate/ApplicantMembershipController.java:22) | GET `/applicants/me/membership`, `/status`; POST `/activate` | Owner membership, onboarding destination, activation recovery |
| [RazorpayWebhookController](E:/zaylope/backend/src/main/java/com/zaylope/registration/payment/RazorpayWebhookController.java:12) | POST `/webhooks/razorpay` | Public provider endpoint authenticated by signature, not applicant cookie |
| [DailyPromotionController](E:/zaylope/backend/src/main/java/com/zaylope/registration/affiliate/DailyPromotionController.java:9) | POST `/applicants/me/promotions/daily/claim`, `/authorize`, `/displayed` | Authenticated active affiliate; daily ownership/date/claim checks |
| [EmailPolicyController](E:/zaylope/backend/src/main/java/com/zaylope/registration/common/validation/EmailPolicyController.java:8) | GET `/validation/email-policy` | Public input-policy metadata |
| [AdminController](E:/zaylope/backend/src/main/java/com/zaylope/registration/admin/AdminController.java:45) | POST `/admin/auth/login`, `/logout`; GET `/auth/me`, `/metrics`, `/applicants`, `/applicants/{id}`, `/payments`, `/affiliates`, `/audit-logs`; POST applicant approve/reject/document review; GET private document content | Separate admin principal/session/authorization; never reuse as applicant password API |

The Axios client already sends credentials and `X-Zaylope-Request: 1`, sanitizes error responses, and has a timeout. Error contracts use ProblemDetail-style `code`/`detail`; session restoration additionally uses `sessionScope`, `identityAuthenticated`, `eligibleStep`, `canAccessDashboard`. Preserve these contracts while making their types consistent.

## 3. Current database model and relationships

**Migration-defined, not inspected live.** Existing migration head: V14. V12 is an identity/session hardening migration; V13 preserves email local-part case with binary collation and legacy-equivalence flags; V14 adds daily promotion delivery.

| Table / aggregate | Relationships and important constraints in source |
|---|---|
| `applicants` | Root BIGINT UNSIGNED ID. Name, email/mobile, verification/provenance, pending reservations, Google subject/provider, consent/submission/payment/approval fields, legacy affiliate ID projection. Unique registration ID, Google subject, active email reservation, pending mobile reservation, generated verified email/mobile keys and legacy affiliate ID. No applicant password column. |
| `applicant_access_sessions` | Many per applicant; FK to applicant, unique hashed token, scope, creation/expiry/revocation. No proven recent-authentication method/time or credential version. |
| `applicant_onboarding_sessions` | Short-lived Google complete-profile/link flow; unique hashed token; nullable target applicant FK; subject/email claims, expiry/consumption/revocation. |
| `applicant_auth_challenges` | Applicant FK; unique applicant+purpose and issuance ID; channel, hashed destination/code, expiry, attempts, consumption/status/version. LOGIN, draft recovery, legacy email recovery and Google-link purposes. |
| `applicant_verification_codes` | Applicant FK; unique applicant+channel; contact OTP challenge state and keyed hashes. |
| `otp_abuse_limits` | Hashed bucket primary key; durable applicant/destination/IP request windows, no raw contact output. |
| `mobile_registration_locks` | Mobile lock key plus applicant ownership/expiry metadata. V12 adds owner index/data; source does not establish a new FK for its applicant_id. Not a second identity authority. |
| `applicant_documents` / `applicant_document_audit_events` | Applicant document FK; unique applicant+type/storage identifier; private-storage references and audit history. |
| `applicant_bank_details` | At most one per applicant via unique FK; encrypted account number, masked/last-four projection, holder/bank/IFSC and consent timestamp. Preserve BANK_ENCRYPTION_KEY. |
| `payment_orders` | Many per applicant, unique gateway order ID, applicant FK; amount in integer paise/currency/status. |
| `payment_transactions` | Order and applicant FKs, unique gateway payment ID; capture/signature/status metadata. Cross-owner/order consistency is also enforced in services. |
| `payment_webhook_events` | Durable provider-event/deduplication records; verify actual primary/unique indexes in live metadata. |
| `affiliate_memberships` | At most one per applicant; unique applicant, Affiliate ID and referral code; applicant FK and status/activation/tier. Canonical membership identity for the dashboard. |
| `daily_affiliate_id_counters` | One serial counter per Kolkata business date, primary key date; locked allocation in REQUIRES_NEW transaction. |
| `affiliate_popup_daily` | Applicant FK, composite PK applicant+popup_type+popup_date; hashed claim, expiry, authorization and displayed timestamps. V14 is not confirmed deployed. |
| `admin_users`, `admin_sessions`, `admin_approval_history` | Separate staff credential/session domain; unique staff identity and session token, approval history linked to applicants. |
| `flyway_schema_history` | Deployment history; contents/existence unknown in current database. |

No new duplicate-contact or missing-index condition in live data can be asserted without credentials. JPA annotations are not proof of actual MySQL constraints, especially with `ddl-auto=none`.

Approved read-only inspection when credentials become available must confirm `DATABASE()='zaylope'` before all other queries, set the connection read-only, use timeouts, and inspect only metadata and aggregate counts. The existing `AuthenticationSchemaReadOnlyAuditTest` does not start Spring or Flyway. Its audit table allowlist omits newer popup/bank/document/counter/admin tables, so supplement its metadata coverage rather than treating it as a complete current schema inventory. Query plan:

```sql
SELECT DATABASE() AS schema_name, @@version AS mysql_version;
SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLLATION_NAME,
       EXTRA, GENERATION_EXPRESSION
FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = 'zaylope';
SELECT TABLE_NAME, INDEX_NAME, NON_UNIQUE, SEQ_IN_INDEX, COLUMN_NAME
FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = 'zaylope';
SELECT TABLE_NAME, CONSTRAINT_NAME, COLUMN_NAME,
       REFERENCED_TABLE_NAME, REFERENCED_COLUMN_NAME
FROM information_schema.KEY_COLUMN_USAGE WHERE TABLE_SCHEMA = 'zaylope';
-- Only if the history table exists:
SELECT installed_rank, version, description, success
FROM zaylope.flyway_schema_history ORDER BY installed_rank;
```

Then return counts only for duplicate verified keys/subjects, expired reservations, verification-provenance inconsistencies, session scope mismatches, duplicate memberships and divergent legacy/member Affiliate IDs. Never return contact values, hashes/tokens, account numbers, documents or credentials. No repair/update/baseline/migration is authorized by this audit.

## 4. Existing authentication state machine

1. Anonymous visitor creates a manual draft: validated name/mobile/email, expiring reservations and an opaque `ONBOARDING` cookie. A registration capability is intentionally not proof of contact ownership.
2. Select either channel. Contact OTP is bound to applicant, purpose, channel, destination and issuance, with expiry and abuse budgets. Success records only the proven contact and rotates ONBOARDING to AUTHENTICATED.
3. Verified-contact OTP login resolves that contact to the same applicant. It rechecks restriction/current contact ownership at verification, consumes the challenge and rotates the session.
4. Draft recovery is an explicitly separate email challenge for an uncommitted active reservation; legacy email recovery re-proves `LEGACY_UNKNOWN` provenance. Neither is a password-reset credential.
5. Google token verification checks signature/audience/issuer/expiry/subject; returning identity is keyed by Google `sub`. New profile completion uses server-side onboarding sessions. Existing account linking requires proof through its verified contact. Non-authoritative external Google email requires independent verification.
6. Server destination policy applies in this order: restricted → RESTRICTED; eligible active lifetime membership → DASHBOARD; paid but not eligible → ACTIVATION_RECOVERY; invalid personal details → ACCOUNT; no trusted verified contact → VERIFY; pending order → PAYMENT_STATUS; otherwise PAYMENT.
7. Frontend maps these to `/affiliate`, `/register?step=1/2/3/4`; `/welcome` remains the membership overview. The affiliate gate independently reconfirms membership.
8. Consent/submission precedes payment. Server verifies signature, captured amount/currency and order ownership; captured-payment persistence is separated from activation so retries do not require charging again. Membership activation is idempotent and uses locked applicant/membership persistence plus the daily ID allocator.
9. Logout revokes current token; logout-all revokes applicant sessions. Absolute lifetime defaults to 30 minutes; no sliding renewal/refresh token was found. F05 covers expired-session logout.

F01 is an exception to the intended contact-proof boundary, not an accepted state transition.

## Findings: relevant code, cause, impact and proposed correction

### F01 — High: secondary contact is falsely verified (Broken)

Evidence: [ApplicantAuthChallengeService.java:144](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantAuthChallengeService.java:144), [line 274](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantAuthChallengeService.java:274), [line 333](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantAuthChallengeService.java:333). With explicit outcomes enabled, request lookup can issue LOGIN to the existing verified channel when the entered identifier is unverified. Verification detects `challenge.getChannel() != channel` and then executes `applicant.markEmailVerified(...)` or `markMobileVerified(...)` for the entered contact.

Cause: proof of the existing login method is conflated with possession of the secondary identifier. Impact: a member can bind an unowned secondary contact as a trusted login identifier; future contact lookup/recovery can lead to wrong-account access or ownership conflicts. Enabled by default in the dev profile; the unsafe verification branch itself is not conditioned on the request feature flag. Correction: trusted-channel OTP may authenticate the existing applicant, but must leave secondary verification unchanged; require a distinct challenge delivered to the secondary contact before binding it. Bind challenge purpose and both old/new ownership states explicitly. Add regression tests in both feature-flag modes, for both channel directions and contact changes between request/verify. No live exploit was attempted.

### F02 — High: applicant credential/recovery subsystem does not exist (Missing)

Evidence: [Applicant.java:47](E:/zaylope/backend/src/main/java/com/zaylope/registration/applicant/Applicant.java:47), [ApplicantLoginController.java:96](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantLoginController.java:96), [Login.jsx:254](E:/zaylope/frontend/src/Pages/Login/Login.jsx:254); source search finds applicant OTP/Google flows but no password credential, create/change/login/reset routes. Admin password code belongs to `admin/AdminPasswordEncoder.java`, not applicants. Cause: existing product was passwordless. Impact: the requested options are unavailable; routing draft recovery as forgot password would create a false security boundary. Correction: add the single optional credential and scoped reset/grant architecture below after F01, without adding a users table or copying admin APIs.

### F03 — Medium: established-member account editing is unavailable (Partially implemented)

Evidence: [AffiliatePage.jsx:72](E:/zaylope/frontend/src/features/affiliate/pages/AffiliatePage.jsx:72) explicitly says profile editing/contact changes need a service; [ApplicantDocumentService.java:230](E:/zaylope/backend/src/main/java/com/zaylope/registration/document/ApplicantDocumentService.java:230) rejects submitted/paid name edits; [ApplicantVerificationService.java:481](E:/zaylope/backend/src/main/java/com/zaylope/registration/verification/ApplicantVerificationService.java:481) requires draft status and lines 127/208 reject replacement of verified contacts. Cause: writes model onboarding, not account maintenance. Impact: member updates cannot persist through My Account. Correction: reuse existing name/contact endpoints and validation, move shared operations into an account-aware service, and add explicit trusted-session/step-up branches for established members while retaining draft behavior. Do not remove draft/submission guards globally. Only pending verified-contact replacement needs new operations.

### F04 — Medium: email identity equivalence is inconsistent (Broken contract)

Evidence: [ApplicantRegistrationWriter.java:95](E:/zaylope/backend/src/main/java/com/zaylope/registration/registration/ApplicantRegistrationWriter.java:95) calls `findByEmailIgnoreCaseAndEmailVerifiedAtIsNotNull`; [GoogleAuthService.java:172](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/GoogleAuthService.java:172) uses exact lookup; [ApplicantAuthChallengeService.java:545](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantAuthChallengeService.java:545) uses exact plus legacy-only fallback; [V13](E:/zaylope/backend/src/main/resources/db/migration/V13__preserve_case_sensitive_email_local_parts.sql:1) preserves local-part case. Cause: different generations of identity policy coexist. Impact: manual/Google registration and OTP lookup can disagree on whether a contact already exists. Correction: use one resolver honoring the existing case-sensitive flag and explicitly approved legacy collision rules. Do not silently lowercase, merge or rewrite accounts; audit collisions first.

### F05 — Medium: expired-session logout cannot clear its cookie (Broken)

Evidence: [ApplicantSessionFilter.java:70](E:/zaylope/backend/src/main/java/com/zaylope/registration/session/ApplicantSessionFilter.java:70) requires a valid session for `/auth/logout`; [ApplicantLoginController.java:256](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantLoginController.java:256) contains the cookie-clearing logic that an expired request cannot reach. Cause: logout cleanup is gated like a privileged mutation. Impact: expired/revoked or Google-onboarding-only sessions can receive 401 instead of idempotent logout; frontend retains a failure message. Correction: allow origin/header-protected logout to revoke any supplied valid token and always clear applicant/onboarding cookies; keep logout-all owner-authenticated. Verify absent, expired, revoked and provider-onboarding cookies.

### F06 — High: deployment profile/cookie behavior is inconsistent (Partially implemented)

Evidence: [application.properties:8](E:/zaylope/backend/src/main/resources/application.properties:8) defaults to dev; lines 144/152 repeat `applicant.session.secure-cookie` with different environment names. [application-prod.properties](E:/zaylope/backend/src/main/resources/application-prod.properties:1) defaults Secure=true using `SESSION_SECURE_COOKIE`; [application-production.properties](E:/zaylope/backend/src/main/resources/application-production.properties:1) does not provide that Secure override. [ApplicantSessionService.java:112](E:/zaylope/backend/src/main/java/com/zaylope/registration/session/ApplicantSessionService.java:112) uses HttpOnly, SameSite=Lax, path `/`, and configuration-dependent Secure. Cause: overlapping deployment conventions. Impact: similarly named production profiles can produce different cookie security; accidental dev deployment enables mocks/explicit outcomes. Correction: one documented production profile and cookie variable, fail startup on insecure production cookies/mock OTP/mock payments, verify actual HTTPS/proxy deployment. Preserve the bank encryption key.

### F07 — High: real SMS is absent and development OTPs are logged (Missing / unsafe development behavior)

Evidence: [VerificationDeliveryConfiguration.java:42](E:/zaylope/backend/src/main/java/com/zaylope/registration/config/VerificationDeliveryConfiguration.java:42) returns an unavailable non-mock mobile lambda; [DevelopmentOtpDelivery.java:13](E:/zaylope/backend/src/main/java/com/zaylope/registration/verification/DevelopmentOtpDelivery.java:13) logs `code={}`. OTP mocks are profile-guarded, but the default profile is dev. Cause: local sink substitutes for transport. Impact: production mobile login cannot deliver; local logs contain authentication secrets. Correction: implement one provider adapter behind the existing interface, sanitize all logs, use controlled test sinks for fixtures, validate provider/config availability and fail production configuration closed. SMTP exists but live delivery remains unverified.

### F08 — High before My Account bank editing: insufficient bank-update policy (Partially implemented)

Evidence: [ApplicantBankDetailsController.java:55](E:/zaylope/backend/src/main/java/com/zaylope/registration/applicant/ApplicantBankDetailsController.java:55) permits PUT with session plus `isMobileVerified()`, accepts only NotBlank holder/bank/IFSC, and has no recent-authentication, explicit consent/version or concurrency field. [ApplicantBankDetails.java:75](E:/zaylope/backend/src/main/java/com/zaylope/registration/applicant/ApplicantBankDetails.java:75) assigns consent timestamps automatically. Cause: onboarding storage exists without a complete security/account policy. Impact: an established session can replace sensitive bank data; email-only members have different access rules; consent time is not evidence of explicit consent. Correction: preserve ciphertext/key and masked response, define banking-specific step-up/eligibility (may legitimately be stronger than registration), validate lengths/IFSC, record actual consent, audit and control concurrent replacements before exposing editing. Do not weaken mobile verification merely to match registration OR semantics.

### F09 — Medium: OTP delivery is not durable across crashes (Partially implemented)

Evidence: [LoginOtpDeliveryDispatcher.java:43](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/LoginOtpDeliveryDispatcher.java:43), [ContactOtpDeliveryDispatcher.java:25](E:/zaylope/backend/src/main/java/com/zaylope/registration/verification/ContactOtpDeliveryDispatcher.java:25): AFTER_COMMIT asynchronous events and JVM-local dedup maps; no durable outbox. Cause: committed challenge and transport event are separate lifetimes. Impact: crash/queue rejection between commit and delivery can leave a valid challenge that was never sent; dedup is not cross-node. Correction: define accepted/queued versus delivered semantics, safe resend and failure reconciliation; add an outbox only if required delivery reliability justifies it. Never persist/log raw OTPs in a general outbox; use an explicitly reviewed encrypted short-lived delivery envelope or another secure dispatch design. Do not claim exact-once provider delivery.

### F10 — Medium: session assurance is too coarse for credentials/contact changes (Partially implemented)

Evidence: [ApplicantLoginController.java:211](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantLoginController.java:211) intentionally returns `authenticated=true` for any active capability, separately exposing `identityAuthenticated`; [ApplicantAccessSessionRepository.java:13](E:/zaylope/backend/src/main/java/com/zaylope/registration/session/ApplicantAccessSessionRepository.java:13) stores/project scopes but no recent proof method/version. [ApplicantSessionFilter.java:103](E:/zaylope/backend/src/main/java/com/zaylope/registration/session/ApplicantSessionFilter.java:103) has test-compatibility fallback that labels an ID-only session AUTHENTICATED. Cause: capability and identity are combined in legacy contracts; step-up did not exist. Impact: new password/account code could accidentally trust an onboarding flag or a stale authenticated session. Correction: typed session contract, require identity scope plus current eligibility, add recent-proof/grant metadata and fail-closed projection resolution. Remove the runtime compatibility fallback after updating mocks. No current live fallback exploit is asserted: its two repository queries ordinarily resolve the same token.

### F11 — Medium: public outcome and destination leakage is profile-dependent (Partially implemented)

Evidence: [ApplicantAuthChallengeService.java:144](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/ApplicantAuthChallengeService.java:144) returns ACCOUNT_NOT_FOUND, CONTACT_VERIFICATION_REQUIRED, ACCOUNT_UNAVAILABLE and masked verified destination; [application-dev.properties:26](E:/zaylope/backend/src/main/resources/application-dev.properties:26) enables explicit outcomes; [Login.jsx:262](E:/zaylope/frontend/src/Pages/Login/Login.jsx:262) renders them. Cause: usability and anti-enumeration policies conflict across profiles. Impact: account/contact status can be enumerated when enabled; the UI stores/masks the entered secondary identifier even when the OTP was sent elsewhere. Correction: decide one public privacy policy, default generic uniform requests and statuses/timing, show trusted-channel choice only in a scoped proof context, and use a safe explicit challenge-destination contract. Never let UI messaging imply the unverified identifier was proven.

### F12 — Medium: Google draft handling can fork applicant identity (Partially implemented)

Evidence: [GoogleAuthService.java:184](E:/zaylope/backend/src/main/java/com/zaylope/registration/auth/GoogleAuthService.java:184) releases an unverified draft's reservations; profile completion around line 376 creates a new Applicant. Cause: abandoned-draft protection intentionally avoids trusting an unverified phone, but does not converge the draft row into one identity. Impact: method changes can create retained duplicate draft rows/history even though the verified subject is unique. Correction: distinguish unauthenticated garbage drafts from an ownership-proven recoverable draft; after trusted email/subject proof, transactionally reuse an eligible matching draft where safe. Never merge committed/paid members automatically or transfer trust to the draft phone. Define legacy email matching first (F04).

### F13 — Medium: success messages overstate payment/account state (Broken UI contract)

Evidence: [PaymentCheckout.jsx:129](E:/zaylope/frontend/src/Pages/Register/components/PaymentCheckout.jsx:129) treats paid and not PENDING_ACTIVATION as active; [PaymentService.java:297](E:/zaylope/backend/src/main/java/com/zaylope/registration/payment/PaymentService.java:297) can return `paid=true` with REVOKED membership. The verify-success branch around [PaymentCheckout.jsx:265](E:/zaylope/frontend/src/Pages/Register/components/PaymentCheckout.jsx:265) similarly does not positively require ACTIVE + Affiliate ID. [Login.jsx:381](E:/zaylope/frontend/src/Pages/Login/Login.jsx:381) displays success after any resolved verify response without an explicit authenticated/scope assertion. Cause: HTTP success or lack of a pending flag substitutes for a positive domain success predicate. Impact: restricted/incomplete/malformed outcomes can show misleading success even though the downstream dashboard gate still blocks access. Correction: typed response/domain guards, confirmed authenticated scope for login, ACTIVE + Affiliate ID for membership success; distinguish captured payment from membership access. Retain pending/restricted error screens. Track/clear delayed navigation timers so an unmounted form cannot navigate later.

### F14 — Low/medium: receipt and card export limitations (Partially implemented / Missing)

Evidence: [receiptPdf.js:28](E:/zaylope/frontend/src/utils/receiptPdf.js:28) accepts paymentId **or orderId** as proof input; line 57 hardcodes Verified & Captured; line 46 rounds paise to whole rupees; line 11 strips non-ASCII names. [MembershipComponents.jsx](E:/zaylope/frontend/src/Pages/Welcome/MembershipComponents.jsx:1) displays the card but has no export function. Cause: a convenience client-generated PDF is not a server-verifiable receipt; card export was not implemented. Impact: generic reuse could label an order as captured, lose fractional amounts or names; users cannot download a membership card. Current member DTO normally supplies captured transaction references, so this is not proof that current stored receipts are invalid. Correction: require server-confirmed captured receipt data, format exact paise, support names, and clearly label downloadable card/receipt authenticity; add export to the existing card component only after approval. Do not add payment logic in the browser.

### F15 — High deployment risk: startup migrations and mock payment switch need controls (Implemented but not operationally verified)

Evidence: [FlywayConfiguration.java:25](E:/zaylope/backend/src/main/java/com/zaylope/registration/config/FlywayConfiguration.java:25) invokes `flyway.migrate()` with baseline-on-migrate; [V12](E:/zaylope/backend/src/main/resources/db/migration/V12__harden_auth_identity_verification_and_sessions.sql:1) revokes sessions, updates records, deletes obsolete lock rows and drops an old table. [RazorpayService.java:184](E:/zaylope/backend/src/main/java/com/zaylope/registration/payment/RazorpayService.java:184) and line 214 accept mock signatures when mockGateway=true; no analogous production-profile rejection to the OTP guard was found. Cause: startup/development behaviors are environment switches rather than independently proven deployment controls. Impact: merely starting the app may change the main schema/history/data; a wrongly enabled mock payment configuration can bypass real verification. Correction: read-only schema/history preflight, explicit reviewed migration deployment and production startup guards; preserve payment service behavior and do not replay migrations. Neither condition was exercised live.

### F16 — Low/medium: duplicate components and stale guidance (Partially implemented architecture cleanup)

Evidence: [App.jsx:36](E:/zaylope/frontend/src/App.jsx:36) redirects `/dashboard`; [Dashboard.jsx](E:/zaylope/frontend/src/Pages/Dashboard/Dashboard.jsx:72) is retained but unrouted. [VerificationPanel.jsx:262](E:/zaylope/frontend/src/Pages/Register/VerificationPanel.jsx:262) requires mobile first/both contacts but has no caller; routed Register instead imports VerificationMethodSelector. BankDetailsForm is retained but has no active account integration. [authentication-and-sessions.md](E:/zaylope/docs/04-modules/authentication-and-sessions.md:1) names old session/challenge tables; [otp-verification.md](E:/zaylope/docs/04-modules/otp-verification.md:1) describes mobile-first behavior. Cause: retained earlier iterations and documentation drift. Impact: future work can revive conflicting rules or duplicate account services. Correction: document active call paths now; consolidate shared state/verification UI incrementally when touched. Preserve unused screens/files unless deletion is explicitly approved; do not rebuild the dashboard or remove them as audit cleanup.

### F17 — Deployment blocker: live database compatibility and new unique constraints cannot be verified (Blocked)

Evidence: [AuthenticationSchemaReadOnlyAuditTest.java:15](E:/zaylope/backend/src/test/java/com/zaylope/registration/auth/AuthenticationSchemaReadOnlyAuditTest.java:15) requires explicit target/credentials; current datasource password/username placeholders could not resolve. [V13](E:/zaylope/backend/src/main/resources/db/migration/V13__preserve_case_sensitive_email_local_parts.sql:1) and [V14](E:/zaylope/backend/src/main/resources/db/migration/V14__add_daily_promotional_delivery.sql:1) define expected constraints, not deployed facts. Impact: cannot prove schema version, identifier collisions, FK signedness, current constraint presence, membership projection integrity or daily uniqueness. Correction: supply a read-only connection to the approved schema, complete metadata/count inspection, then approve any additive migration with a rollout plan. Do not alter existing rows to force constraints to pass.

## 5. Proposed registration and login workflows

**Registration:** keep name/mobile/email collection and password-free draft creation. Accept either mobile OTP, email OTP, or authoritative Google email proof. Leave the other contact explicitly unverified. A verified contact upgrades the session, then the existing consent/submission/payment/activation flow continues. Optional password creation is a subsequent authenticated account action, never a signup prerequisite or an automatic side effect.

**Lookup versus proof:** either identifier may locate an account, but lookup cannot change verification flags. If the entered identifier is unverified, authenticate through an already trusted method without revealing unnecessary account information; only a separate proof delivered to the new contact can bind it. Never send a login/reset code to an unverified contact as independent authorization. If the identifier is ambiguous among draft rows, do not choose “latest applicant” as a security identity rule.

**OTP:** keep existing request/verify endpoints, challenge binding, limits and session rotation; correct F01 and response privacy. **Google:** keep subject-based return login and existing ownership linking; converge applicant resolution through the same resolver, without merging paid accounts by email strings. **Password:** resolve the identifier to that same applicant, verify the optional credential and the approved assurance policy, then issue the same server session and use the same destination policy. Never create a new member because a password is absent or login fails.

**Routing after every method:** server supplies eligibleStep/canAccessDashboard; active lifetime members enter `/affiliate`; incomplete users resume the correct step. Keep restriction/paid-but-pending states explicit and do not treat password creation as membership activation. Password/OTP/Google choices do not exempt one another from restriction checks.

## 6. Password credential and recovery architecture

Recommended model: one optional `applicant_password_credentials` row keyed by applicant_id FK/PK, containing encoded password hash, algorithm/cost metadata (normally in the encoding), credential version and creation/change timestamps. Absence of a row means password not configured. Keep Google subject/OTP contacts in existing applicant/challenge structures; do not introduce a parallel auth_provider owner.

Use Argon2id through an audited Java implementation with random salt, bounded input, calibrated resource cost and versioned rehash. OWASP's current baseline is 19 MiB, two iterations and parallelism one; production calibration can increase it. Do not use plain SHA-256, reversible encryption or BANK_ENCRYPTION_KEY for passwords. Admin legacy hash helpers are not an applicant credential design. [OWASP password storage guidance](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html).

**Eight-character policy:** an optional OTP/Google alternative does not turn a password-only login into MFA. Recommend minimum **15 characters** if password alone may issue a session, with at least 64 supported characters, breached/common-password blocking, full-string hashing, paste/password-manager support, rate limiting and no arbitrary composition or periodic-change rule. If eight characters are retained, password must not issue a full session alone: require an appropriate independent second factor on every such authentication, including recovery and fallback. Exactly eight characters or an eight-character maximum is not recommended. Email OTP should not be advertised as NIST-compliant out-of-band MFA; NIST expressly excludes email for that purpose. Preserve existing email login as a separately assessed product method rather than falsely certifying its assurance. [NIST SP 800-63B-4 authenticator requirements](https://pages.nist.gov/800-63-4/sp800-63b/authenticators/).

**Creation/change:** require AUTHENTICATED scope and recent trusted proof, independent of how old the cookie is. Prefer a short-lived one-use step-up grant bound to applicant, session, purpose and credential version. For an existing password, require current password plus approved step-up where policy demands it; a passwordless account uses its existing trusted method. Update credential atomically, rotate current session, revoke other sessions and invalidate outstanding reset/grant operations. Never mark contacts verified as a credential side effect.

**Forgot/reset:** public request returns generic accepted behavior for existing, missing, passwordless and restricted accounts. Deliver a recovery challenge only to a currently verified contact under the approved recovery policy. Successful proof yields a limited reset grant, not a full login session. Store only a cryptographic digest of a high-entropy reset secret; bind owner/purpose/expiry/version; consume and update the credential in one transaction. Reject replay, reuse across users/purposes, expired or superseded grants and concurrent duplicate submissions. Revoke all applicant sessions on reset, notify through a trusted contact and return to login; do not automatically log in with the reset URL. A lower-assurance recovery method must not silently defeat the chosen password/MFA policy. Keep the existing draft-recovery endpoint separate.

Conceptual APIs, subject to contract review: PUT `/applicants/me/password` for initial creation/change under step-up; POST `/auth/login/password` (and second-factor completion only if that policy is selected); POST `/auth/password-reset/request`, `/verify`, `/confirm`; purpose-bound step-up request/verify under the existing authentication service. Implement each missing capability once, not separate email/mobile password APIs. Extend existing challenge purposes where their semantics fit; use one shared short-lived operation-grant storage model for reset/step-up/contact replacement rather than three overlapping token systems.

## 7. My Account integration

- Enhance the existing `/affiliate/account`; reuse `/auth/me`, session/registration state, membership DTO and existing card/receipt UI. For trusted but incomplete members, offer a shared account/security view through the onboarding flow or a lightweight `/account` alias to the same component, not another dashboard or identity system. Membership gating must not prevent a trusted incomplete applicant from managing credentials.
- Display name, masked contacts with independent verified status, linked Google state, password-configured state, membership/ID and session controls. Return only necessary fields; a credential-state flag is owner-only.
- Extend existing profile endpoint/service with an explicitly reviewed established-account policy and normal validation; preserve draft behavior. Do not let profile DTOs set verification/payment/approval/ID fields.
- Contact replacement: fresh proof of an existing trusted method, verify the new destination, check/reserve uniqueness, then atomically replace the identifier, provenance and old challenges. Keep old verified contact usable until replacement succeeds; prevent removing the last trusted method. Notify the old contact, rotate/revoke sessions as policy requires. Reuse `/verification/mobile` and `/email` validation and challenge services without reusing LOGIN purpose to establish new contact ownership.
- Bank information remains masked and encrypted. Expose editing only after F08 policy approval and tests. Name/contact success UI follows committed backend response and rehydration; never show success optimistically or merely because a request returned HTTP 200.
- Preserve existing membership card, receipt and support links. Add missing card export to MembershipCard rather than drawing a duplicate card.

## 8. Reusable building blocks

Frontend: AuthLayout/AuthBackground/authTokens, BackToHome, GoogleAuthButton/GoogleAccountCard, FormControls/StatusMessage, OtpInput, VerificationMethodSelector/ChannelVerifiedCard, registration validators/cooldowns, Axios API client, authRedirect, AffiliateLayout/navigation, Dialog, PromotionCarousel/DailyPromotion, MembershipCard/AccountOverview, receiptPdf. Use existing forest/emerald tokens, Manrope/Inter, focus styles, 44px controls and reduced-motion handling.

Backend: Applicant/ApplicantRepository; canonical normalization/EmailContactPolicy; ApplicantSessionService/Principal/Scope/filter; OTP hasher and durable abuse budgets; contact/auth challenge repositories and dispatch interfaces; Google verifier/onboarding/link service; MembershipActivationPolicy.resolveDestination; PaymentPersistenceService/PaymentService; AffiliateMembershipPersistence/ID allocator; owner-scoped DTO/controller patterns. Refactor only shared decisions actually needed for account maintenance; do not clone controllers or create an all-purpose rewritten authentication layer.

## 9. Required migrations, subject to schema preflight

No migration is written or applied in this audit. Reserve actual numbers only after reading the live history and rechecking the repository head.

1. Existing V14 daily-delivery rollout is separate work already authored; do not duplicate its table. Its deployment cannot be assumed.
2. Add optional applicant credential table, one row per applicant, restrictive FK and no backfilled/default passwords.
3. Add the minimum recent-auth/session credential-version metadata and shared operation-grant persistence required by the approved step-up/reset design. Unique hashed secrets, owner/purpose/session binding, expiry/consumption, versioning and lookup/expiry indexes. If extending the current challenge model can represent a step-up safely, reuse it; do not overload draft recovery or numeric OTP as a reusable high-entropy reset token.
4. Add pending contact-change fields/records only where the existing applicant reservation/challenge structures cannot safely preserve the old contact while a new one is pending. Uniqueness for pending and verified ownership must be explicitly reconciled. Reuse current verified-key constraints; do not add conflicting unconditional email/mobile uniques.
5. Add account-security audit/consent storage only for events/fields absent from current records; do not reuse document/admin audit tables with misleading semantics. A durable delivery outbox is conditional on the approved operational reliability target.

Preflight: metadata/signedness/collations/FKs, generated-key expressions, collisions under the approved resolver, schema history, legacy verification provenance, data retention and transaction/index compatibility. No destructive edits, historical migration changes, automatic baseline, duplicate-account deletion or encryption-key replacement. Existing V12 contains data-changing operations and cannot simply be replayed as an “additive repair.”

## 10. Security requirements and policy decisions

Required: TLS/Secure HttpOnly cookies; exact-origin/custom-header protection and credentialed CORS; no authorization based on browser storage; no applicant IDs accepted as ownership; generic public authentication/recovery errors; rate limits on account/destination/IP with trusted proxy configuration; persistent attempts across resend; constant-time secret comparison; no tokens/OTPs/passwords/PII in logs; short-lived purpose-bound proofs; session rotation/revocation; current restriction checks; account updates atomic with uniqueness; backend-confirmed success; payment/affiliate IDs immutable to profile updates.

Policy decisions required before implementation:

1. Password-only login minimum 15, or eight-plus mandatory suitable second factor on every password login? Recommended: 15-plus password-only if independent password login is required; add stronger step-up for sensitive changes. Do not ship an eight-character password-only fallback.
2. Which recovery methods meet the intended account assurance when only email or only mobile is verified? What support process applies after loss of all trusted methods? No automatic merge by contact string.
3. Keep current case-sensitive local-part policy and legacy flags, or approve an explicit alternative with collision review? Do not change it implicitly in password lookup.
4. Recent-authentication window, session absolute/idle lifetime, “remember me,” reset/change revocation and Google authentication freshness requirements. A new GIS token alone must not be presumed to prove an interactive recent Google reauthentication.
5. Ownership/account enumeration UX, including masked destination display before proof.
6. Name-edit policy after submission and stronger banking-specific verification/consent requirements. Registration OR verification does not settle payout identity requirements.
7. Registration draft reuse across Google/manual flows, retained duplicate drafts and provenance repair procedure. Any existing falsely verified contacts need a separately approved evidence-based remediation; never bulk-clear records in this phase.
8. Production profile name, SMS/email provider readiness, delivery reliability, rate-limit proxy topology, security-event/credential retention and audit access.

No particular NIST assurance level is claimed for the current product. Google sign-in, email OTP and SMS OTP have different trust properties and must be assessed, not labelled interchangeable MFA merely because they appear on the same page.

## 11–12. Exact implementation order, dependencies, acceptance and tests

| Phase / dependency | Scope | Acceptance criteria and mandatory tests |
|---|---|---|
| A. Read-only deployment/schema preflight; before any schema/rollout | Resolve DB audit blocker; record actual migrations/constraints and production profile; approve password/recovery/equivalence policy | SELECT-only correct schema, no sensitive row output, no migrations/startup; record collisions/counts; verify table signedness/generated keys/history and popup deployment. Stop on mismatch; no forced repair. |
| B. Contact-proof and session correctness; depends on policy, before credentials | Fix F01, F04, F05/F10/F11; centralize identity resolution without rewriting flows | Email-only and mobile-only registration pass; unverified secondary lookup never marks ownership; challenge delivered to A cannot verify B; ambiguous lookup rejected; Google/OTP resolve same owner; old/expired/revoked/logout-all cases; wrong-scope/foreign-owner/CSRF/origin/replay/expiry/resend/restriction tests in both explicit-outcome modes; success only on explicit domain result. |
| C. Credential/step-up foundation; depends on A+B | Approved additive credential/session/grant migration and password creation/change | Existing applicants remain passwordless; ONBOARDING/stale sessions cannot set passwords; trusted recent OTP/Google policy accepted; one credential per applicant; password blocklist/length/Unicode/no truncation, calibrated hashing, upgrade path; transaction rollback/retry/concurrency; other sessions revoked; no key/PII logging. Test migration on isolated fixture only. |
| D. Password login; depends on C | Add optional method to existing Login and same session/destination resolver | Same applicant/affiliate ID across password/OTP/Google; no credential means generic failure without creating it; full assurance gate before session; restriction and rate-limit/credential-stuffing/dummy-hash/timing tests; correct onboarding destination for every state; no eight-character-only bypass or fallback. |
| E. Forgot/reset; depends on C+D and approved recovery policy | Verified-contact recovery and one-use reset grant, separate from draft recovery | Missing/passwordless/restricted/eligible requests have uniform public semantics; no delivery to unverified contacts; malformed/expired/replayed/cross-user/cross-purpose tokens rejected; concurrent confirms yield one success; hash and grant consumption commit together; revoke sessions/reset grants; no automatic login; failure never shows success. Lost-contact/support path explicit. |
| F. My Account; depends on B+C, credentials controls after D/E | Enhance existing account page; reuse profile/contact endpoints, add missing replacement operations and shared incomplete-member access | Changes survive reload/device login via MySQL; stale sessions/foreign owners cannot mutate; contact uniqueness races, replacement failure and last-trusted-method protection; committed updates rehydrate UI; bank-specific step-up/consent/concurrency if approved; preserve existing member/card/receipt/support flows. No profile field can change payment/ID/trust flags. |
| G. Presentation and operational release; depends on preceding acceptance | Optional card export/receipt correction, provider/profile readiness, daily migration verification and end-to-end regression | Reuse theme/shared components; no rebuild. Desktop/tablet/320px, keyboard/focus/reduced-motion; explicit authenticated/ACTIVE success; actual isolated MySQL concurrent OTP/reset/credential/contact/ID/popup tests; provider sandbox/test delivery with no live charges; first/repeated login, refresh, logout/restart, cross-device and midnight; membership pending/retry/duplicate webhook cases; frontend lint/build and relevant backend unit+safe integration suites. Review production configuration/migrations separately before deployment. |

Implementation is stopped pending approval. Database inspection and production-readiness claims remain explicitly limited by unavailable credentials and unexecuted live integration tests.
