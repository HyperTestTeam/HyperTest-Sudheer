# Affiliate onboarding fix — 27 November 2026

## Root cause and observed baseline

The global reset in `src/index.css` sets `* { margin: 0; padding: 0; }`. Native modal dialogs rely on the browser's `margin: auto` to center inside their fixed viewport insets. The original `.af-dialog` rule did not restore that margin. Browser inspection confirmed `position: fixed`, `inset: 0px`, `margin: 0px`, and a rectangle starting at `(0, 0)` for all three steps.

The original modal also used content-driven height. At 1366 × 768 the measured heights were 473.75, 496.14 and 528.53 pixels. Longer text therefore moved its footer and, in shorter viewports, overflowed the modal. Background scrolling was not locked and promotion autoplay did not know a modal was open.

## Implemented changes

- Restored explicit fixed viewport insets and automatic margins in affiliate dialog styling. Native `showModal()` and its fixed full-screen backdrop retain top-layer placement, focus containment and background interaction blocking.
- Added a 580 × 590 desktop onboarding card, responsive width and `100dvh` height cap, 20px radius, 28px desktop / 20px mobile padding, and a footer outside the scrollable content. Every step keeps the same dimensions at a given viewport.
- Added scroll locking that preserves and restores existing root/body overflow and body padding, compensating for removed scrollbar space.
- Kept Escape dismissal and focus restoration; added unique accessible title IDs and explicit `aria-modal`. Close and navigation controls meet the 44px minimum target.
- Replaced isolated product art with three original, consistent SVG scenes: shopping catalog/phone/products; product-to-link/copy workflow; social sharing/activity/sample rupee commission.
- Added the requested copy and card order, a concise preview-mode notice, animated progress dots, 200ms step transitions and a 250ms opening animation, with reduced-motion overrides. Steps never advance automatically.
- Added user-scoped preference keys derived from a SHA-256 digest of the server-confirmed public Affiliate ID. Names, email addresses and raw IDs are not written to storage. These preferences do not participate in membership or authentication decisions. The old global v1 flag is not copied to other users.
- Added Replay Introduction to the Learning Centre. Replay opens at step one and returns keyboard focus to its initiating control when closed.
- Suspended promotion autoplay while onboarding or the navigation modal is open; normal autoplay resumes after dismissal.

## Relevant files changed or created

Modified:

- `src/features/affiliate/components/Dialog.jsx`
- `src/features/affiliate/components/Carousel.jsx`
- `src/features/affiliate/layouts/AffiliateLayout.jsx`
- `src/features/affiliate/pages/AffiliatePage.jsx`
- `qa/affiliate-check.cjs` (new control labels and asynchronous filter assertions)
- `qa/login-validation-check.cjs` (dismisses the new introduction through its UI instead of a global storage flag)

Created:

- `src/features/affiliate/components/onboarding/WelcomeModal.jsx`
- `src/features/affiliate/styles/onboarding.css`
- `src/features/affiliate/utils/onboarding.js`
- `public/affiliate/onboarding/onboarding-discover.svg`
- `public/affiliate/onboarding/onboarding-create-link.svg`
- `public/affiliate/onboarding/onboarding-share-earn.svg`
- `qa/onboarding-before.cjs`, `qa/onboarding-check.cjs`, `qa/onboarding-unit.mjs`
- This report.

No dependency, backend, database, payment, registration or authentication business logic change was required. Existing unrelated uncommitted changes were preserved.

## Verification

- `npm run lint`: passed without warnings.
- `npm run build`: passed.
- Existing relevant unit suites plus affiliate and onboarding suites: 69 tests passed, zero failures.
- `node qa/onboarding-check.cjs`: passed 30 viewport/step cases and interaction checks.
- All three steps tested at 320 × 568, 375 × 667, 390 × 844, 768 × 1024, 1280 × 720, 1366 × 768, 1440 × 900 and 1920 × 1080.
- Centering, stable card dimensions, image decoding, visible footer controls, no page overflow and no unnecessary desktop internal scrolling were asserted.
- Continue, Previous, Skip, Close, Start exploring, replay, per-user persistence, refresh, Escape, keyboard containment/focus restoration, background scroll lock/restoration and promotion pause/resume were exercised.
- An automated axe WCAG A/AA scan of the open introduction reported zero violations. Browser runtime exceptions were empty.
- 125% and 200% zoom-equivalent reflow cases were tested by emulating CSS viewport and device-pixel ratio through CDP. **Native browser-toolbar zoom was not exercised.** At 200% the inner content scrolls while close/navigation remain available.

Tests render the actual production bundle against controlled session/membership HTTP fixtures; they do not bypass the guards or make live backend/payment/provider calls. Evidence is stored in ignored `qa/artifacts/onboarding-results.json`.

## Actual before/after captures

All desktop pairs were captured at 1366 × 768 from the production UI, before and after this change:

| Step | Before | After |
| --- | --- | --- |
| Discover | [Before](../../../qa/artifacts/onboarding-before-1.png) | [After](../../../qa/artifacts/onboarding-after-1.png) |
| Create link | [Before](../../../qa/artifacts/onboarding-before-2.png) | [After](../../../qa/artifacts/onboarding-after-2.png) |
| Share / track | [Before](../../../qa/artifacts/onboarding-before-3.png) | [After](../../../qa/artifacts/onboarding-after-3.png) |

Mobile captures: `qa/artifacts/onboarding-mobile-1.png` through `onboarding-mobile-3.png`. Zoom-equivalent captures: `onboarding-zoom-125-1.png` through step 3, and `onboarding-zoom-200-1.png` through step 3.
