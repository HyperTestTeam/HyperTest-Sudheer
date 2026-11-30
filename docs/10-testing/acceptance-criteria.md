# Acceptance and verification criteria

These are verification prompts for the product and engineering owners, not recorded test results or approved business policy.

| Area | Verification question |
|---|---|
| Registration | Are registration state, validation errors, verification, and submission responses consistent with approved requirements? |
| OTP/auth | Do purpose-specific challenges, configured delivery, session creation, expiry, logout, and failure handling work in the target profile? |
| Password | Are create/login/recovery/change disabled or enabled according to approved policy and configuration? Are reset and session behaviors tested? |
| Profile | Are only intended profile fields readable/updatable by the owning applicant? |
| Membership/payment | Does server-confirmed provider status govern access and receipt state? Are business amount/term/refund rules approved? |
| Affiliate/promotions | Is persisted daily state correct for applicant/date? Are demo catalog/earnings clearly distinguished from live records? |
| Data handling | Are document/bank access, storage, retention and deletion policies approved and tested without real personal data? |
| Deployment | Do health, CORS, cookies, SPA route fallback, migration and rollback checks pass in an approved pre-production environment? |

No application acceptance, browser, production, or security test was performed as part of this documentation task. Current implementation mapping is in [feature traceability](../03-architecture/feature-traceability.md); unresolved policy is in [pending decisions](../02-requirements/pending-business-decisions.md).
