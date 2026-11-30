# Shared footer, dashboard density and promotion carousel refinement

## Implemented scope

The affiliate layout now renders the existing `src/Components/Footer/Footer.jsx` through the compatibility export in `components/navigation/AffiliateFooter.jsx`. There is one footer instance after the page content, inside the main content column. It is neither sticky nor fixed, and never appears inside the sidebar.

The public Footer component, Footer.css, brand component, social icons, contact configuration, legal-link configuration and copyright content were not changed. Absolute React Router destinations and the original mailto/tel links are reused. Currently unconfigured social destinations remain disabled and the existing empty legal-link list remains unchanged.

The layout uses CSS Grid (`276px minmax(0, 1fr)`, including sidebar spacing), a 250px independently scrolling sidebar, 64px desktop/tablet header and 56px mobile top row, compact 145px welcome card, 44px navigation rows and 18–24px content spacing. Tablet navigation uses the existing native dialog drawer. Mobile bottom navigation is ordered Home, Store, Create Link, Activity, Profile, with safe-area-aware content padding.

Footer container queries select four, two or one columns according to available dashboard width. Affiliate-wide element selectors were reduced in specificity and footer buttons excluded from affiliate font inheritance so the public footer retains its authored styling. Main-content focus targets have scroll margins for the sticky header/search row. At page bottom, the footer's copyright row clears the fixed mobile navigation.

## Carousel findings and fix

The previous implementation used a shared boolean for mouse hover and keyboard focus; either event could overwrite the other pause reason. It checked reduced motion only when its timer effect ran, so preference changes did not independently restart/stop the timer. Native `scrollBy({behavior:'smooth'})` also provided neither a specified 400ms transition nor a seamless loop: the final position rewound to the start.

The existing onboarding `suspended` prop was already cleared on dismissal; a permanent onboarding latch was not reproduced. Hovering a banner or focusing its link deliberately pauses autoplay, and reduced motion deliberately disables it. These conditions can explain a stationary carousel without a failed timer.

Promotions now use a dedicated `PromotionCarousel` with:

- One 5000ms interval and cleanup on pause/unmount.
- Independent manual, hover, campaign-link focus, onboarding/drawer, document-visibility and reduced-motion state.
- Live media-query/visibility listeners with cleanup.
- A rotating four-position buffer, one-card advancement and a 400ms ease-in-out transform. Rebase occurs without animation, allowing a seamless return from the sixth campaign to the first.
- Two visible banners where the content width permits, and one banner with a partial next-card preview on mobile.
- Previous/next arrows, synchronized six-position pagination, pause/play, mouse dragging and touch swiping.
- Only visible slide links in the tab order; hidden buffer slides are excluded from accessibility navigation. Promotion titles and CTAs remain HTML.

Product and tutorial rails retain their native scrolling implementation. Their navigation step now reads the actual CSS gap instead of assuming an 18px gap when the compact layout uses 16px.

## Components and assets

Added reusable dashboard components:

- `components/dashboard/PromotionCarousel.jsx`
- `components/dashboard/SectionHeader.jsx`
- `components/dashboard/TutorialCard.jsx`
- `components/dashboard/ProductCarousel.jsx`
- `components/dashboard/DealAlert.jsx`
- `components/dashboard/CampaignCalendar.jsx`

Modified affiliate files:

- `layouts/AffiliateLayout.jsx`: main-content/footer placement, compact layout styles and mobile navigation order.
- `pages/AffiliatePage.jsx`: shared dashboard components and six-campaign carousel.
- `components/navigation/AffiliateFooter.jsx`: re-exports the original public Footer; duplicate footer markup removed.
- `components/Carousel.jsx`: gap-aware manual navigation.
- `styles/affiliate.css`: prevent generic affiliate styles from overriding the public footer.
- `styles/refinement.css` (new): compact layout, responsive campaign rail and scoped footer container queries.
- `mocks/promotions.js` (new): six clearly labeled demonstration campaigns.

Six original local SVG compositions, all with 600 × 330 source dimensions:

- `public/affiliate/banners/share-shop-earn.svg`
- `public/affiliate/banners/flash-deals.svg`
- `public/affiliate/banners/trending-collections.svg`
- `public/affiliate/banners/links-earnings.svg`
- `public/affiliate/banners/member-benefits.svg`
- `public/affiliate/banners/discover-collections.svg`

These are authored vector illustrations, not product photography or competitor artwork. Campaigns contain no claimed live discounts or commissions. No dependencies were added.

## Verification

- `npm run lint`: passed with no warnings.
- `npm run build`: passed.
- Existing relevant unit suites plus affiliate/onboarding suites: 69 tests passed, zero failures.
- Affiliate browser regression: all 20 routes, eligibility redirects, search/filter/sort, previews/sharing, notifications, keyboard controls and responsive overflow checks passed.
- Onboarding regression: 30 viewport/step cases, per-user persistence, focus restoration, scroll lock, promotion pause during onboarding and resume after dismissal passed.
- New refinement browser suite: nine widths (320, 375, 390, 768, 1024, 1280, 1366, 1440 and 1920), footer placement, footer style/content parity, nested-route links, FAQ destination, back-to-top focus, bottom-navigation clearance, header/sidebar dimensions and above-the-fold density passed.
- Public footer element screenshots were byte-for-byte identical before/after at 1440, 768 and 390 pixels.
- Actual automatic transition completion times from the live browser run: 5286, 10302, 15268, 20284, 25300 and 30283 milliseconds. These include the approximately 400ms animation and browser sampling delay; consecutive transitions were approximately five seconds apart. The sixth transition completed the loop to the first campaign.
- Previous/next, dots, hover and keyboard-focus pause, reduced-motion changes, desktop dragging and mobile touch swiping passed. The visible settings menu is removed; the carousel's accessible description explains how focus pauses automatic rotation.
- Existing public footer browser suite: ten browser groups across ten widths passed, with zero footer accessibility violations. Its existing 200% CSS reflow case reports unrelated public Membership-page overflow outside the footer, with zero overflowing footer descendants.
- Scoped axe WCAG A/AA checks for the shared footer and promotional controls reported zero violations. Browser runtime exception lists were empty.

Browser suites render the actual production bundle using controlled API fixtures. They do not bypass the eligibility guards or perform live OTP, payment, database or external-account actions. No authentication, membership, payment or backend business logic was changed. All work remains uncommitted.

QA changes: `qa/refinement-before.cjs`, `qa/refinement-check.cjs`; updated `qa/affiliate-check.cjs` and `qa/onboarding-check.cjs` for the new carousel state; production fixture helper now serves the root public route correctly; fixture runner allows the existing footer suite.

## Actual screenshots

| View | Before | After |
| --- | --- | --- |
| Desktop dashboard | [Before](../../../qa/artifacts/dashboard-refinement-before-1440.png) | [After](../../../qa/artifacts/dashboard-refinement-after-1440.png) |
| Tablet dashboard | [Before](../../../qa/artifacts/dashboard-refinement-before-768.png) | [After](../../../qa/artifacts/dashboard-refinement-after-768.png) |
| Mobile dashboard | [Before](../../../qa/artifacts/dashboard-refinement-before-390.png) | [After](../../../qa/artifacts/dashboard-refinement-after-390.png) |
| Desktop affiliate footer | [Before](../../../qa/artifacts/affiliate-footer-before-1440.png) | [Shared footer](../../../qa/artifacts/affiliate-footer-after-1440.png) |
| Tablet affiliate footer | [Before](../../../qa/artifacts/affiliate-footer-before-768.png) | [Shared footer](../../../qa/artifacts/affiliate-footer-after-768.png) |
| Mobile affiliate footer | [Before](../../../qa/artifacts/affiliate-footer-before-390.png) | [Actual page bottom](../../../qa/artifacts/affiliate-footer-page-after-390.png) |

[Complete mobile footer component](../../../qa/artifacts/affiliate-footer-mobile-full.png) and [tall mobile viewport](../../../qa/artifacts/affiliate-footer-mobile-full-page.png) were captured at 390 × 1200. The isolated component capture temporarily hides only the fixed bottom navigation; the separate page capture retains all interface controls. Standard 390 × 900 page-bottom evidence shows the copyright and bottom navigation together. Desktop/tablet component captures isolate the footer from sticky controls; the separate page captures retain the interface.

Public footer captures: [desktop](../../../qa/artifacts/public-footer-after-1440.png), [tablet](../../../qa/artifacts/public-footer-after-768.png), [mobile](../../../qa/artifacts/public-footer-after-390.png). Detailed measurements and timing are in `qa/artifacts/refinement-results.json`.

## Remaining limitations

Catalog, offers, commissions and attribution remain explicitly demonstrated data pending their backend integrations. Existing unconfigured legal/social destinations are preserved as supplied. No live provider/payment tests or performance-vitals measurements were performed. The existing public Membership-page overflow in its CSS zoom simulation is outside this footer/dashboard change.
