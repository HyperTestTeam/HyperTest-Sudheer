# Daily promotion implementation handoff

Implemented the approved popup without replacing the dashboard, its six banners, introduction, notification UI, membership flow or payment integration. No commits, pushes or database actions were performed.

## Delivered behavior

- Dashboard-only display after verified active membership, successful catalog loading, completed/dismissed introduction, decoded reused artwork and a 1300ms delay. Network latency adds to that delay. Hidden documents and competing dialogs cannot claim/open a promotion. Failed requests skip the visit without blocking navigation.
- Session-owned claims under `/api/v1/applicants/me/promotions/daily/{claim,authorize,displayed}`. Identity comes exclusively from `ApplicantSessionPrincipal`; existing session-scope, origin and request-header filters remain in force. Membership eligibility is checked on every mutation. The claim response supplies eligibility; no redundant preliminary GET is required.
- One unique `(applicant_id, popup_type, popup_date)` row, Kolkata server calendar dates, hashed opaque claim tokens and transactional row locking. Separate affiliates and days have independent rows. Thirty-second uncommitted claims can be reclaimed. Authorization consumes eligibility; rendered acknowledgement records `displayed_at` immediately after native dialog opening, independent of dismissal. No daily localStorage flag is used.
- Durable at-most-once authorization is the approved delivery policy. After authorization, a crash, route change, tab closure or lost response/acknowledgement can consume the day without a confirmed visible impression. `authorized_at` and `displayed_at` remain separate, so unconfirmed delivery is not fabricated. Before authorization, abandoned claims expire safely. The normal client never retries opening an authorized popup.
- Three requested headlines, qualified demonstration copy, working store/learning/sample-earnings CTAs and existing original onboarding illustrations. Reuses `PromotionCarousel` in a configurable single-slide mode, with the existing rail retained. The rail now uses the required 5000ms default instead of its previous 1000ms source interval. No packages added.
- 350ms entrance/exit/slide effects, manual arrows/dots, pause, hover/focus/hidden-document suspension and reduced-motion manual mode. Native dialog semantics, focus containment/restoration, Escape, visible 44px close control, scroll lock and responsive 760px maximum layout. Underlying promotional rail pauses while open. Previous-day dialog closes at the server-derived midnight deadline; the next readiness cycle can claim the new day.
- Existing local demonstration notifications are preserved; no browser permission prompt or push implementation was added.

## Files created

- `backend/src/main/java/com/zaylope/registration/affiliate/DailyPromotionController.java`
- `backend/src/main/java/com/zaylope/registration/affiliate/DailyPromotionService.java`
- `backend/src/main/java/com/zaylope/registration/affiliate/DailyPromotionRepository.java`
- `backend/src/main/resources/db/migration/V14__add_daily_promotional_delivery.sql`
- `backend/src/test/java/com/zaylope/registration/affiliate/DailyPromotionServiceTest.java`
- `backend/src/test/java/com/zaylope/registration/affiliate/DailyPromotionControllerTest.java`
- `backend/src/test/java/com/zaylope/registration/affiliate/DailyPromotionMySqlTest.java`
- `frontend/src/features/affiliate/components/dashboard/DailyPromotion.jsx`
- `frontend/src/features/affiliate/data/dailyPromotions.js`
- `frontend/src/features/affiliate/styles/dailyPromotion.css`
- `frontend/qa/daily-promo-check.cjs`
- `frontend/qa/daily-promo-strict-check.cjs`
- Approval artifacts: `frontend/qa/daily-promo-mockup.cjs`, `docs/previews/daily-promotion/PROPOSAL.md`, nine approval screenshots.
- Delivery artifacts: this file, twelve actual implementation screenshots and `implemented/results.json`.

## Existing files modified

- `frontend/src/features/affiliate/components/dashboard/PromotionCarousel.jsx`: reuse controls/timer in configurable single-slide mode; 5000ms default.
- `frontend/src/features/affiliate/components/Dialog.jsx`: native modal opens in a layout effect so rendered acknowledgements follow actual opening; existing semantics/cleanup retained.
- `frontend/src/features/affiliate/layouts/AffiliateLayout.jsx`: expose introduction readiness and competing header-panel state; reset readiness during member changes.
- `frontend/src/features/affiliate/pages/AffiliatePage.jsx`: mount daily promotion only on dashboard, key by affiliate identity, suspend underlying rail.

All pre-existing unrelated modifications were retained. Several existing affiliate files were already untracked before this task; this list identifies this task's edits rather than attributing the whole feature directory to this work.

## Verification results

- `npm run lint`: PASS, no warnings on final source.
- `npm run build`: PASS, final production bundle built.
- `node --test qa/affiliate-unit.mjs qa/onboarding-unit.mjs`: PASS, 5 tests.
- `node qa/daily-promo-check.cjs`: PASS, 15 scenario groups against the production bundle using shared in-memory HTTP fixtures. Covers initial delay/impression, same-day refresh/routes/login/logout, actual Chrome process restart, independent users, concurrent tabs and separate device contexts, next-day eligibility, API 503, introduction priority, server midnight closure, all slides/CTAs, 5000ms autoplay, pause/hover/focus/reduced motion, keyboard containment/restoration, Escape and scroll lock.
- Production screenshots: all three slides at 1440, 768, 390 and 320px widths. Dialog/control bounds verified, including minimum 44px controls. Recorded heights stay stable between slides: approximately 456px desktop/tablet, 586px at 390px, 642px at 320px (at 844px viewport height).
- `node qa/daily-promo-strict-check.cjs`: PASS against the Vite development server with actual React StrictMode effect replay. Route cancellation, exactly one claim/authorization/impression, close cleanup, independent eligibility after an account changes in the live session, and sticky close visibility at 320×568 after scrolling.
- `node qa/onboarding-check.cjs`: PASS, 30 existing viewport/step cases, persistence, focus, navigation, scroll lock and autoplay suspension.
- Java unit/regression group 1: 23 tests PASS (`DailyPromotionServiceTest`, `ApplicantSessionFilterTest`, `ApplicantRequestSecurityFilterTest`).
- Java unit/regression group 2: 63 tests PASS (`DailyPromotionControllerTest`, `SecurityRegressionTest`, `ApplicantSessionServiceTest`, `ApplicantLoginControllerTest`, `ApplicantVerificationServiceTest`, `ApplicantVerificationControllerTest`, `ApplicantRegistrationWriterTest`, `ApplicantSubmissionControllerTest`, `PaymentServiceTest`, `RazorpayServiceTest`). Total: 86 executed tests, zero failures/errors.
- `DailyPromotionMySqlTest`: compiled successfully, 1 SKIPPED because explicit isolated fixture opt-in was absent. It does not drop tables/databases/records. Existing destructive MySQL integration harnesses were not run. Full `mvn test` was therefore not run.
- Java and localhost development browser checks required sandbox escalation. Java/localhost were unavailable inside the sandbox; the same checks completed outside it. Temporary Vite servers were stopped afterward.

## Database rollout and remaining limitations

V14 creates only `affiliate_popup_daily`, with a composite primary key and a restrictive FK to the migration-defined `applicants.applicant_id BIGINT UNSIGNED`. No existing data or encryption/payment/session configuration changes. The migration was written and reviewed against repository schema definitions, not applied to a running schema. Current configuration already enables Flyway; deploying/restarting the backend can apply pending migrations, so review the JDBC target, existing column signedness and Flyway history first. Preserve `ddl-auto=none`; do not baseline/replay historical migrations or use `zaylo_db` to make this change pass.

Real MySQL row-lock/unique-constraint concurrency remains unverified. The opt-in test requires a newly provisioned empty schema named `zaylope_popup_test_*`, `DAILY_PROMO_MYSQL_TEST=true`, `DAILY_PROMO_TEST_JDBC_URL`, `DAILY_PROMO_TEST_DB_USER` and `DAILY_PROMO_TEST_DB_PASSWORD`. It refuses populated schemas, creates only its isolated fixture tables/rows, exercises eight concurrent transactional claims and retains the fixture for inspection. Run selected class with `./mvnw.cmd -o "-Dtest=DailyPromotionMySqlTest" test` after authorizing/configuring that target.

Browser multi-device/restart/login scenarios use controlled HTTP sessions and shared fixture state, not real authenticated physical devices or a live MySQL service. OTP/provider login and real payment transactions were not exercised; their selected mocked regressions passed. Screenshot fixtures block external resources, so Google-hosted fonts use the existing system fallbacks in captures; production CSS still uses the existing Manrope/Inter theme tokens. Existing external font loading and PWA functionality were not changed or newly certified.

The approved at-most-once crash window remains intentional. Schema rollout and a real MySQL concurrency run are still required before calling this production-verified.
