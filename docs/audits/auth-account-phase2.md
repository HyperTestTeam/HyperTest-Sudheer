# Phase 2 — Authentication foundation implementation evidence

Completed 28 November 2026, Asia/Kolkata. Scope: approved authentication/contact/session corrections only. No applicant passwords, password reset, new My Account UI, bank-key change, live payment, commit or push.

## Corrected defects and API behavior

1. **Secondary-contact ownership (F01):** `ApplicantAuthChallengeService` now accepts either registered identifier as a lookup, but sends LOGIN proof only to a currently trusted contact. Success creates the usual authenticated session without marking the lookup contact verified. The HMAC for an alternate-contact challenge additionally binds the normalized lookup identifier; the existing hash column is reused. Switching identifiers, changing the secondary contact, replay, cross-purpose verification and old unbound alternate-contact codes cannot reuse that proof. Existing ordinary same-contact hashes remain compatible. No existing applicant or challenge row was repaired/rewritten by this task.
2. **Ambiguous identity/privacy (F04/F11):** bounded candidate queries refuse ambiguous unverified contacts; no newest-row selection or automatic merge. Public OTP requests return generic accepted/challenge/timing/message fields, with no account-existence outcome, actual destination or registered-contact mask. The obsolete explicit-outcomes flag was removed. Registration, OTP and Google resolution now use exact current-email matching plus legacy-only equivalence/reservation fallback. New local-part case sensitivity is preserved; verified contacts and subjects remain unique in MySQL.
3. **Races/attempts:** request/resend operations lock the applicant before the challenge. Verification first reads only an owner-ID scalar (not a stale managed challenge), then locks applicant and challenge in the same order and rechecks issuance/owner. This serializes first issuance and successful verification. Five incorrect codes lock a challenge; retries after locking return the attempt-limit result. Locking no longer bypasses the original resend cooldown. Existing durable destination/IP budgets remain separate from resend deadlines and survive new issuances.
4. **Sessions/logout (F05/F10):** a fully authenticated session cannot be minted for an applicant without trusted contact proof. Scope-less sessions and ID-only compatibility lookup fail closed. Logout no longer requires an active applicant cookie before reaching its cleanup; it revokes any supplied valid token and clears applicant/onboarding cookies even for absent/expired cookies. Logout-all remains authenticated. Existing origin/header protections remain active. Issuance/clearing use matching name/path/HttpOnly/SameSite/Secure attributes.
5. **Production cookies (F06):** one base Secure-cookie property supports the existing `APPLICANT_SESSION_SECURE_COOKIE` name and `SESSION_SECURE_COOKIE` compatibility fallback. Both `prod` and `production` default to Secure=true and reject an explicit insecure setting at startup. Local dev remains compatible with HTTP/Secure=false. This does not assert that a deployed server has correct HTTPS/proxy configuration; the default application profile is still dev and deployments must explicitly select production.
6. **Separate remaining-contact proof:** existing send/verify endpoints can prove a remaining registered contact after submission when the applicant has a trusted contact and the caller has AUTHENTICATED scope. Old onboarding capabilities cannot use that submitted-account path. Verified contact replacement/editing still retains its existing restrictions. No My Account controls or contact-replacement workflow were added.
7. **No OTP secrets in the development sink:** `DevelopmentOtpDelivery` logs only that mock delivery was skipped and the channel; it no longer prints code/destination. Fixture tests capture generated codes through test doubles. The sink does not send real messages and is not a production SMS adapter.

Endpoint URLs and request DTOs are unchanged. Existing LOGIN, recovery and Google-link purposes are retained and kept separate. Public `outcome` remains null rather than returning ACCOUNT_NOT_FOUND/CONTACT_VERIFICATION_REQUIRED; consumers should use accepted/challenge metadata and treat acceptance as a privacy-preserving request acknowledgement, not delivery or authentication success. OTP verification still returns authenticated/sessionScope/eligibleStep and rotates the same cookie. Remaining-contact verification is independent of login proof.

## Frontend integration

`Login.jsx` reuses existing AuthLayout, shared controls and OtpInput. It now displays generic trusted-contact instructions instead of implying a code was sent to the entered unverified identifier. Recovery and login challenge headings are distinct; Change details returns to the entered identifier.

Only challenge metadata is saved in sessionStorage, never code digits. Refresh restores identifier/recovery state and backend timing offsets. Successful verification removes consumed challenge metadata. Request sequencing prevents stale responses; the authentication navigation timer is cleared on reset/unmount, and success disables duplicate verification.

The verification-attempt lock and retry timer are separate from the resend deadline. Backend retry timestamps are translated using server/client offset; malformed HTTP 200 responses cannot show login success or navigate. Confirmed AUTHENTICATED scope and a server destination are required. Active members use the existing dashboard gate; incomplete members resume onboarding. No dashboard, registration, receipt, membership, bank or payment UI was rebuilt.

## Actual database inspection

Existing settings were found in **Windows User environment**, although the initial process environment lacked them. `backend/start-backend.cmd` uses process-local values and prompts for the database password; it starts Spring Boot, so it was inspected but **not run**. No credential was generated, printed, saved into source, or changed globally. Existing `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` were loaded from User scope into test processes only. BANK_ENCRYPTION_KEY was not read or replaced.

The existing read-only audit was expanded to bank/document/counter/lock/webhook/popup metadata and aggregate relationship checks. It checked the configured `127.0.0.1:3306/zaylope` target, set the connection read-only and rolled back its read transaction. No application context, Flyway initialization or scheduled cleanup was started.

Observed database: MySQL **8.0.43**; Flyway baseline **9**, followed by successful **10, 11, 12, 13**. Actual relevant counts:

| Table | Rows |
|---|---:|
| applicants | 28 |
| applicant_auth_challenges | 3 |
| applicant_verification_codes | 22 |
| applicant_access_sessions | 35 |
| otp_abuse_limits | 107 |
| applicant_onboarding_sessions | 2 |
| affiliate_memberships | 2 |
| payment_orders / payment_transactions | 8 / 6 |
| applicant_bank_details | 4 |
| applicant_documents / document audit events | 4 / 7 |
| mobile_registration_locks | 14 |
| payment_webhook_events | 0 |
| daily_affiliate_id_counters | 2 |

Verified email/mobile generated-key unique indexes, Google-subject uniqueness and binary email/Google-subject collations are present. Metadata captured columns, generated expressions, indexes and relevant foreign keys. There were **0** duplicate verified email keys, verified mobile keys or Google subjects; **0** payment/order ownership mismatches, orphan memberships or conflicting non-null legacy/member Affiliate IDs. There are **3 malformed stored email values**; values were not exposed and records were not edited. Aggregate trusted-email count is 13, verified-mobile count 10; counts overlap and are not separate identities.

`affiliate_popup_daily` is absent and V14 is not in migration history. The existing daily-popup source therefore remains undeployed at the DB level and gracefully skips on service failure. **No Phase 2 schema migration is required**, because new proof binding fits the existing keyed hash. V14 was neither modified nor applied. Do not start the existing backend against the main schema as an incidental verification step: its configured Flyway startup can apply pending migrations. Any V14 application still needs its separate reviewed rollout.

Detailed metadata/aggregate-only generated evidence is in `backend/target/auth-main-schema-audit.json`. No sensitive row values are included in the report.

## Tests and their actual limits

Final successful results across the scoped runs cover **128 distinct backend checks**: **123** unit/controller/configuration checks, **1** read-only main-schema audit and **4** actual isolated MySQL/JPA checks. There are **0 remaining failures/errors/skips** among these selected checks. Counts are deduplicated by test class/method; successive reruns are not added as extra coverage.

| Executed run | Pass/fail result |
|---|---|
| Scoped authentication/Google/contact/session/registration/payment/ID suite, including audit and first three MySQL tests | 120 passed, 0 failures/errors/skips |
| Final focused contact/session/cookie/origin suite after additional boundary tests | 49 passed, 0 failures/errors/skips; overlaps the earlier run |
| Final exact/legacy registration and Google lookup regression | 22 passed, 0 failures/errors/skips; overlaps earlier runs |
| New real session expiration/revocation test, selected alone | 1 passed, 0 failures/errors/skips |
| Frontend `npm run lint` | Passed, no final warnings |
| Frontend `npm run build` | Passed |
| `node --test qa/auth-login-cooldown-unit.mjs qa/affiliate-unit.mjs qa/onboarding-unit.mjs` | 10 passed, 0 failed |
| Production-bundle `auth-foundation-check.cjs` | 9 browser scenario groups passed |
| Existing production-fixture login cooldown/recovery harness | 7 browser scenario groups passed |
| `git diff --check` for scoped source | Passed |

Initial attempts caught stale message/heading assertions and a test-only reserved email TLD that failed the existing identifier validator. Fixtures were corrected without weakening validation, and all affected checks were rerun successfully. No unresolved test failure is hidden by the final totals.

Actual MySQL tests use new uniquely named `zaylope_phase2_test_*` schemas, created only after checking the source target and confirming the generated name does not already exist. They copy **table definitions only**, never application rows, and use actual Spring Data JPA repositories and MySQL transactions for authentication/session checks. No table/schema/record is dropped, and fixtures are retained for inspection. They exercise:

- Eight concurrent valid verifications: exactly one success and one session; secondary mobile stays unverified.
- Four concurrent request calls: one challenge row and one issuance/send count, with generic accepted responses for contention/cooldown.
- Actual durable abuse-budget storage: five verification-budget operations remain available despite send cooldown.
- Actual session lookup: token resolves after creation, fails after revocation, and fails after advancing the verification clock past expiry.

The credential-loaded invocation is opt-in (`PHASE2_MYSQL_TEST=true`); the test does not start Boot, apply migrations or send email/SMS. Provider and abuse-guard dependencies are mocked in the concurrent login cases, while the separate abuse-budget case uses real SQL. `CREATE TABLE ... LIKE` preserves columns/indexes but not the original foreign keys: this is repository/concurrency evidence, not a full fresh-migration/FK rollout certification. Main-schema FK metadata was inspected separately. Full `mvn test` was not run because unrelated existing integration harnesses can reset schemas.

Browser fixtures verify challenge restoration without saved digits, all five invalid attempts and locking, original resend deadline, separate verification throttling with clock skew, rejection of malformed success, active dashboard routing, incomplete payment-step routing without checkout, logout cleanup, back-navigation, network failure, draft recovery, and mobile/tablet overflow. They intercept API responses against the real production bundle; they are not live OTP/provider browser tests. Screenshots and results: `frontend/qa/artifacts/auth-foundation-390.png`, `auth-foundation-768.png`, `auth-foundation-results.json`, `auth-login-cooldown-results.json`.

## Modified / created files

Existing backend source modified:

- `backend/src/main/java/com/zaylope/registration/applicant/ApplicantRepository.java`
- `backend/src/main/java/com/zaylope/registration/auth/ApplicantAuthChallenge.java`
- `backend/src/main/java/com/zaylope/registration/auth/ApplicantAuthChallengeRepository.java`
- `backend/src/main/java/com/zaylope/registration/auth/ApplicantAuthChallengeService.java`
- `backend/src/main/java/com/zaylope/registration/auth/GoogleAuthService.java`
- `backend/src/main/java/com/zaylope/registration/auth/diagnostics/AuthenticationSchemaAudit.java`
- `backend/src/main/java/com/zaylope/registration/registration/ApplicantRegistrationWriter.java`
- `backend/src/main/java/com/zaylope/registration/session/ApplicantSessionFilter.java`
- `backend/src/main/java/com/zaylope/registration/session/ApplicantSessionService.java`
- `backend/src/main/java/com/zaylope/registration/verification/ApplicantVerificationController.java`
- `backend/src/main/java/com/zaylope/registration/verification/ApplicantVerificationService.java`
- `backend/src/main/java/com/zaylope/registration/verification/DevelopmentOtpDelivery.java`
- `backend/src/main/resources/application.properties`, `application-dev.properties`, `application-prod.properties`, `application-production.properties` (no credential values changed)

New backend source: `backend/src/main/java/com/zaylope/registration/config/ApplicantSessionSecurityConfiguration.java`.

New tests: `AuthenticationFoundationTest.java`, `AuthenticationFoundationMySqlTest.java` under backend auth tests; `ApplicantSessionSecurityConfigurationTest.java` under config tests. Existing updated tests: `LoginEligibilityTest`, `SecurityRegressionTest`, `ApplicantRegistrationWriterTest`, `ApplicantSessionFilterTest`, `ApplicantSessionServiceTest`, `ApplicantVerificationControllerTest`, `ApplicantVerificationServiceTest`. All retain their existing relevant assertions, with mocks/contracts updated for the corrected behavior.

Frontend: modified `frontend/src/Pages/Login/Login.jsx`; added `frontend/qa/auth-foundation-check.cjs`. No new packages. Documentation: updated original audit with a Phase 2 pointer and created this evidence report plus sanitized test/database summary JSON files. Pre-existing unrelated workspace modifications, earlier daily-popup files and original identifiers/membership/payment records were preserved.

## Unresolved items and Phase 3 readiness

- **Real SMS remains unavailable.** There is no approved implemented provider adapter. A provider must be selected/confirmed and wired through existing `MobileOtpDelivery`; do not reintroduce a client-only OTP success path. For the previously documented MSG91 direction, confirm the server authentication key, approved transactional template/flow and sender/DLT configuration required by the selected API, account permissions/credits and test destinations. Existing MSG91 browser-widget IDs/tokens are not a substitute for a server login-OTP delivery adapter. No provider credentials were requested in chat or invented.
- Real SMTP delivery, Google browser-origin integration, production TLS/proxy/cookie behavior and real payment operations were not exercised. Existing mocked regressions passed. No real charge occurred.
- Three malformed existing emails need an explicitly reviewed remediation/ownership decision. No bulk normalization, deletion, merge or verification backfill was performed. Historical false secondary verification cannot be safely undone by guessing from current flags; any remediation needs evidence and approval.
- General post-submission profile/contact replacement, password creation/login/recovery, recent-authentication grants, bank step-up/consent, card export, receipt precision/proof and remaining Phase 1 findings are outside this phase. Established-member contact proof endpoints are available, but no new My Account UI was added.
- Durable OTP delivery outbox, delivery crash recovery and complete multi-node provider dedup remain future reliability work. In-memory delivery dedup is not represented as exactly-once delivery.
- V14 popup rollout remains pending. No main-database migration was applied or needed for these corrections. Backend deployment must account for existing automatic Flyway behavior before startup.

**Phase 3 assessment:** the corrected identity/contact/session foundation is ready for an approved password-architecture implementation phase, with the above integration/operational limits explicit. This is not production-release approval. First settle the accepted password/recovery assurance policy (no eight-character password-only fallback), keep a separate recent-authentication boundary, and preserve the same applicant identity/session/membership resolver. Phase 3 implementation has not begun.
