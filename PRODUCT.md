# Product brief: ZayloPe

## Status and authority

This brief distinguishes the behavior currently present in source from business policy. Existing implementation choices do **not** approve a fee, eligibility rule, program promise, commission, payout, privacy term, or administrator authority. Unresolved policy is tracked in [pending business decisions](docs/02-requirements/pending-business-decisions.md).

## Product purpose

The repository implements a web application for applicant onboarding and a member-facing affiliate experience. The approved customer, program name, commercial positioning, and relationship to any Zaylo shopping service have not been confirmed in the canonical product requirements.

## Current user-facing capabilities

| Capability | Source status | Important boundary |
|---|---|---|
| Public pages and applicant registration | Implemented in frontend/API source | Copy and required disclosures remain subject to product approval. |
| Mobile/email verification and OTP sign-in | Implemented in source | Delivery channels and production credentials are configuration-dependent. |
| Google sign-in, profile completion, and account linking | Implemented in source | Requires valid Google OAuth configuration; runtime behavior has not been validated here. |
| Password creation, login, reset, and change | Implemented behind feature configuration | Backend remains authoritative; enable only after policy and deployment approval. |
| Payment, membership, and applicant status | Implemented in backend source | Provider credentials, configured amount, eligibility, and activation rules require owner confirmation. |
| Affiliate workspace and daily-promotion endpoints | Implemented in source | Workspace catalog/campaign/earnings figures are demonstrations; do not represent them as live commerce or earnings. |
| Applicant profile, bank details, documents, and admin endpoints | Backend modules exist | User-facing availability, access policy, storage policy, and operational ownership require confirmation. |

## Pending Management Confirmation

The fee and currency, whether payment is required, membership duration and benefits, verification order, recovery eligibility, approval/rejection policy, collection of identity/bank data, referral rules, commissions, contest rewards, payout terms, and legal notices are not confirmed by this brief. Track each decision, owner, and date in [pending-business-decisions.md](docs/02-requirements/pending-business-decisions.md). Do not treat source constants or older design documents as approval.

## Product principles

1. Label implemented behavior, configured behavior, demonstration data, and future work separately.
2. Do not promise financial outcomes or live product availability from mock data.
3. Keep secrets and personal data out of documentation and logs.
4. Require an approved policy and owner before enabling payment, identity, bank, or account-security flows in production.
5. Treat production readiness and security clearance as unestablished until their required reviews and runtime evidence exist.

## Related documentation

- [Project overview](docs/01-project/project-overview.md)
- [Project scope](docs/01-project/project-scope.md)
- [Feature traceability](docs/03-architecture/feature-traceability.md)
- [Pending business decisions](docs/02-requirements/pending-business-decisions.md)
