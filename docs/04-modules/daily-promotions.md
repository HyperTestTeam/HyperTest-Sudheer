# Daily promotions

The affiliate dashboard has a daily-promotion UI component backed by authenticated, per-applicant delivery state. Promotion content itself is currently local demonstration data; these endpoints do not establish a live campaign, product offer, or reward.

## API

All endpoints require the applicant session principal:

| Method | Path | Behavior |
|---|---|---|
| `POST` | `/api/v1/applicants/me/promotions/daily/claim` | Request a one-day display claim. |
| `POST` | `/api/v1/applicants/me/promotions/daily/authorize` | Authorize display using the returned token and date. |
| `POST` | `/api/v1/applicants/me/promotions/daily/displayed` | Acknowledge that the display opened; returns `204 No Content`. |

The backend checks active membership, uses `Asia/Kolkata` to derive the day, hashes the claim token for persistence, and limits/reconciles the claim state in `affiliate_popup_daily`. A claim token has a short expiry (30 seconds in the current service). The browser only requests the display after artwork is ready and the document is visible; failures are optional and must not block dashboard access.

## Source and verification

Frontend: `features/affiliate/components/dashboard/DailyPromotion.jsx`, `PromotionCarousel.jsx`, and `data/dailyPromotions.js`. Backend: `DailyPromotionController`, `DailyPromotionService`, and `DailyPromotionRepository`. Schema: V14. Tests: `DailyPromotionControllerTest`, `DailyPromotionServiceTest`, and `DailyPromotionMySqlTest`.

No application or MySQL tests were run for this documentation update. The content, cadence, audience, timezone policy, and popup UX remain subject to [management confirmation](../02-requirements/pending-business-decisions.md).
