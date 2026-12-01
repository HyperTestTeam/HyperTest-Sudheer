# Project scope

This page separates source modules from product scope. Presence of a controller, migration, or screen does not imply that the feature is approved for customer use.

## Implemented in source

- Public SPA routes: `/`, `/about`, `/how-it-works`, `/membership`.
- Applicant registration, verification, registration state and submission.
- OTP login/recovery/registration challenges; Google OAuth, profile completion and OTP account linking.
- Configuration-gated password creation, password login, reset and change.
- Session management, applicant profile endpoints, payment/membership APIs and receipt UI.
- Document, bank-detail and admin modules.
- Affiliate workspace, demonstration catalog/content, and daily promotion delivery-state endpoints.

See the [feature traceability matrix](../03-architecture/feature-traceability.md) for exact source and paths.

## Not established as an approved or live service

Membership pricing/terms and activation policy; production SMS/email/Google/payment integrations; approved document/bank collection policy; live catalog, inventory, affiliate attribution, commission ledger, payouts, contest rewards, and legal notices. These remain **Pending Management Confirmation** or configuration/hosting dependent. Do not equate demo data or backend code with production capability.

The repository is on an integration branch with incoming company deployment changes. Vercel/Render settings and Docker build context remain unverified. Formal security review is **NOT ASSESSED**.
