# Affiliate dashboard implementation

The existing Vite / React application now serves the affiliate workspace at `/affiliate` with nested, lazy-loaded routing. The screenshots informed the fixed header, independently scrolling sidebar, promotion/tutorial rails, product card density and section order. ZayloPe branding, existing design tokens, Lucide icons and six original local SVG product illustrations are used throughout. No dependencies were added.

## Existing flow and navigation

- The application uses the existing credentialed Axios client and HttpOnly server session.
- Login and registration already call `resolvePostAuthRoute`. Active dashboard/welcome outcomes now resolve to `/affiliate`; an explicit membership-overview outcome still resolves to `/welcome`.
- Account, verification, payment and activation/restriction outcomes retain their existing registration destinations.
- Existing payment completion retains its success/status screen and receipt controls. Its existing overview action now opens the affiliate dashboard through the shared resolver.
- `/dashboard` redirects to `/affiliate`. `/welcome` retains the membership card, receipts and account overview, with an additional dashboard link.
- The layout requests `/auth/session`, requires `canAccessDashboard`, then requests `/applicants/me/membership` and requires both `ACTIVE` membership and an Affiliate ID. It rechecks on navigation, focus, page restoration and every minute.
- Failed session checks render a retry screen or use the existing login/registration destinations. Logout calls `/auth/logout`; failed logout does not falsely clear a valid session.
- No local membership flags, test-only auth routes or second authentication implementation were introduced.

## Feature files

```text
src/features/affiliate/
  layouts/AffiliateLayout.jsx
  components/
    Carousel.jsx
    Dialog.jsx
    ProductCard.jsx
    navigation/
      AffiliateHeader.jsx
      AffiliateSidebar.jsx
      AffiliateFooter.jsx
  pages/AffiliatePage.jsx
  routes/navigation.js
  services/catalog.js
  mocks/catalog.js
  styles/affiliate.css
  README.md
public/affiliate/products/
  tote.svg
  headphones.svg
  bottle.svg
  lamp.svg
  speaker.svg
  planter.svg
```

`AffiliatePage` selects substantive page content within the shared layout. The product/deal presentation is one reusable card; promotional, product, collection and tutorial rails share the native scroll-snap carousel. Campaign, onboarding and alert visuals reuse original vector artwork and accessible HTML/CSS instead of duplicating image files. Categories belong only to the explicitly labeled sample catalog, not claimed company inventory.

## Implemented pages and interactions

Home; store; converter; account; earnings; activity; flash deals; most shared; top deals; traffic sources; sale calendar; link shortener preview; marketing assets; smart affiliate recommendations; contest preview; Telegram draft tools; Instagram draft tools; learning; notifications; support.

The home follows the requested promotion → learning → trending products → alerts → calendar → flash deals → most shared → top deals → category collections → best sellers → recommendations → footer sequence.

- 1.8-second promotion autoplay, hover/focus/touch pausing, an accessible Space-key pause toggle, responsive pagination, arrows, swipe/keyboard navigation, reduced-motion handling and disabled boundary controls. Daily promotions retain their separately configured interval.
- Product suggestions, search, category filters, sorting, detail previews, INR prices, sample discounts and commission rates, campaign status/dates and sample popularity.
- Clipboard success/failure feedback, centralized WhatsApp links/messages, native device sharing, Telegram fallback and promotional-message copying. The local catalog is demonstration-only: shares clearly label prices as unverified samples and links as non-tracking until backend affiliate links are available. Shared URLs contain no member identifiers or credentials.
- Three-step introductory modal with progress, next, previous, skip and close; only its non-sensitive dismissal preference is saved locally. The sidebar also restores a non-sensitive scroll offset.
- Native modal focus containment/Escape, dropdown Escape/outside dismissal/arrow navigation, focus indicators, mobile drawer and bottom navigation.
- Notification read/unread controls, local draft messages, asset downloads, readable tutorials and FAQs. External account connection and automation are explicitly unavailable.
- Approved support contact information is reused from the existing footer configuration. Missing legal destinations are disclosed on the support page rather than linked to nonexistent policies.

## Backend/configuration work still required

1. Real Zaylo catalog/search/categories, approved product artwork, stock, prices, commissions and campaign data. Replace the mock catalog adapter and header suggestion source.
2. Server-issued affiliate links, attribution, clicks, orders/conversions, commission ledger, available balance, redemption and payout history. All current business figures and links are labeled demonstrations; the short-link preview is a navigable sample product address, not an operational shortener.
3. Set `VITE_ZAYLO_STORE_DOMAINS` to exact approved catalog hostnames. Blank configuration fails closed. Conversion accepts HTTPS `/products/<id>` URLs on those exact hosts, rejects credentials/nonstandard ports, strips query/fragment data and only previews known sample IDs.
4. Real notifications, push opt-in, account-update workflows, contests and official Telegram/Instagram integrations. No external connection or automation success is simulated.
5. Approved policy pages and official social profile destinations. Existing unset policy/social configuration remains respected.

No Spring Boot, MySQL, migration, Razorpay logic or secret files were changed. Existing documented local security limitations remain; this implementation does not establish production security readiness.

## Verification and artifacts

Run lint/build from `frontend/`:

```powershell
npm run lint
npm run build
```

Unit checks:

```powershell
node --test src/utils/validation.test.mjs qa/messages-unit.mjs qa/login-validation-unit.mjs qa/identity-validation-unit.mjs qa/auth-login-cooldown-unit.mjs qa/footer-unit.mjs qa/runtime-unit.mjs qa/affiliate-unit.mjs
```

The existing seven unit suites passed 64 tests; the additional affiliate suite passed four tests covering fail-closed domain validation, URL confusion, campaign date boundaries and redirect destinations.

Browser checks use installed Chrome and intercepted HTTP fixtures against the actual production build. Guards execute normally against controlled session/membership responses; no database, provider or payment request is sent.

```powershell
$env:CHROME_PATH='C:\Program Files\Google\Chrome\Application\chrome.exe'
node qa/affiliate-check.cjs
node qa/production-fixture-runner.cjs auth-login-cooldown-check.cjs
node qa/production-fixture-runner.cjs identity-validation-check.cjs
node qa/production-fixture-runner.cjs login-validation-check.cjs
```

- Affiliate QA: all 20 routes; home at 320, 375, 390, 768, 1024, 1280, 1440 and 1920 pixels; every route checked for overflow at 320 pixels; images; copy; native sharing adapter and fallback; filters; previews; onboarding; notifications; tutorial focus; drawer; carousel controls/autoplay; logout/back; membership eligibility; refresh; retry.
- Existing login cooldown suite: seven browser scenarios passed.
- Existing registration identity suite: nine browser scenarios passed.
- Updated existing login suite: eight browser scenarios passed, including OTP errors, successful dashboard routing and failed logout recovery. Historical source-rewrite baselining was removed so this verifies the shipped build.
- Automated axe WCAG A/AA checks on desktop and mobile dashboard: no violations in the scanned state. This is not full accessibility certification.
- Browser exception lists were empty. Live end-to-end provider delivery, Razorpay settlement and real membership activation were not exercised. LCP/INP/CLS were not measured.

Generated evidence is in ignored `frontend/qa/artifacts/`: `affiliate-results.json`, `affiliate-accessibility.json`, `affiliate-desktop-viewport.png`, `affiliate-1440.png`, `affiliate-768.png`, `affiliate-390.png`, and the existing suite reports. The production-fixture helper makes browser tests independent of local network/server restrictions.

## Existing files modified

- `.env.example`: documented blank approved-store-domain configuration.
- `src/App.jsx`: lazy nested affiliate routes and dashboard alias.
- `src/utils/authRedirect.js`: active-member destination and retained membership overview.
- `src/Components/PublicLayout/PublicLayout.jsx`: affiliate page metadata.
- `src/Pages/Welcome/MemberWelcomePage.jsx`: dashboard availability copy and navigation, preserving membership/receipt controls.
- `src/utils/validation.test.mjs`, `qa/login-validation-unit.mjs`: updated active-member redirect assertions.
- `qa/login-validation-check.cjs`: verifies current shipped login-to-dashboard behavior.

New QA files: `qa/affiliate-check.cjs`, `qa/affiliate-unit.mjs`, `qa/generate-affiliate-assets.cjs`, `qa/production-fixture-runner.cjs`, `qa/support/production-fixture.cjs`. Asset generation is reproducible with the explicitly named generator; tests do not run that generator or mutate source.

Git changes remain uncommitted. No commit, push, Git configuration change or backend/database operation was performed.
