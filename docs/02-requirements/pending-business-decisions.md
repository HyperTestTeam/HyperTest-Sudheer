# Pending business decisions

Every item below is **Pending Management Confirmation**. Existing code, configuration defaults, historical Phase 1 documents, UI copy, and test fixtures are not approval. Record the decision, approver, date, and affected requirements before changing customer-facing policy.

| Decision | What must be confirmed | Current source boundary |
|---|---|---|
| Product purpose and program name | The service applicants are joining and the approved public description. | Current UI and `PRODUCT.md` do not establish this. |
| Membership fee and terms | Whether payment is required; amount, currency, taxes, duration, benefits, refunds, and renewal. | Backend reads `RAZORPAY_AMOUNT_PAISE`/currency; source values are not approved terms. |
| Eligibility and activation | Required checks, manual approval/rejection authority, restriction handling, and when membership becomes active. | Backend has membership/activation policies and admin routes; confirm the intended policy. |
| Registration and verification order | Required fields, whether mobile or email is verified first, contact-change rules, and expiration behavior. | Registration and verification controllers enforce current source behavior; confirm product requirements. |
| OTP delivery | Allowed channels, production providers, message content, retry limits, and support ownership. | Feature flags and throttles exist; provider configuration is environment-specific. |
| Google account linking | Whether linking is allowed, required proof, and recovery when the Google account is unavailable. | OAuth and OTP-linking endpoints exist; business/account policy remains unconfirmed. |
| Password access | Whether password login/recovery should be enabled, minimum policy, and supported account scenarios. | Backend and frontend feature flags exist; production values must be approved and aligned. |
| Applicant data and documents | Which identity fields/documents are required, consent wording, retention, access, deletion, and storage location. | Document APIs and policy configuration exist; legal/privacy approval is required. |
| Bank details and payouts | Whether bank data is collected, encryption/key operations, payout eligibility and dispute process. | Backend bank module exists; production operations and policy are unconfirmed. |
| Affiliate program | Referral attribution, eligible products, commission calculation, approval, reversals, balance, and withdrawals. | Affiliate UI uses demonstration data; no live attribution/ledger/payout service is documented as connected. |
| Daily promotions | Audience, content approval, frequency, timezone, accessibility, and whether a popup is a product requirement. | Source persists daily delivery state and uses `Asia/Kolkata`; the code's one-per-day behavior is not policy approval. |
| Contests and rewards | Eligibility, dates, terms, prizes, and fulfilment. | UI content is explicitly a preview; no live contest is announced by this register. |
| Admin operations | Roles, authentication, review authority, audit retention, and support escalation. | Admin endpoints exist; operational authorization and procedures require confirmation. |
| Legal and support | Approved terms, privacy notices, contact channels, and response SLAs. | Current support/configuration references do not establish approved legal text or an SLA. |

## Decision process

1. Assign an accountable business owner to each row.
2. Record the approved decision and effective date.
3. Update the linked requirements, product brief, UX copy, and tests together.
4. Keep source/configuration behavior marked as implemented, configured, or pending until verified separately.

Related: [business requirements](business-requirements.md), [business rules](business-rules.md), [project scope](../01-project/project-scope.md), and [implementation status](../12-project-status/implementation-status.md).
