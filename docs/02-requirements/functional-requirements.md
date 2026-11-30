# Functional requirements and source status

This is a capability inventory, not acceptance evidence. The mapped APIs and source are in [feature traceability](../03-architecture/feature-traceability.md).

| Area | Capability represented in source | Qualification |
|---|---|---|
| Registration | Register applicant; retrieve/update registration state; submit | Fields and eligibility policy require product approval. |
| Verification | Email/mobile verification and resend/status flows | Provider availability and delivery are configuration-dependent. |
| Authentication | OTP login, Google OAuth/account linking, session/logout | External provider configuration and deployed cookie behavior are unverified. |
| Password | Create, login, reset and change flows | Optional and gated by backend/frontend settings; management/security approval needed before enabling. |
| Applicant profile | Read/update applicant full-name profile | Broader contact editing is not established by this endpoint set. |
| Membership/payment | Membership state, order/verification/webhook, receipt UI | Live payment and membership terms are not confirmed. |
| Affiliate | Affiliate workspace and daily promotion claim/authorize/displayed APIs | Catalog and earnings remain demo; no live commission/payout guarantee. |
| Documents/bank/admin | Backend modules and endpoints exist | Availability, authorization, privacy, and operations require review. |

Any remaining business requirements are **Pending Management Confirmation**. Build/test/runtime status is separate; this documentation-only task did not run application validation.
