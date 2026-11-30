# Data dictionary

This is a high-level map, not a substitute for the SQL migration definitions. Column types, constraints, indexes, and foreign keys must be read from the matching migration file.

| Data area | Purpose | Source of schema |
|---|---|---|
| Applicant and registration | Applicant identity/profile and onboarding state | Ordered SQL files under `backend/src/main/resources/db/migration/`. |
| Verification/authentication | Verification and authentication challenge/session records | Migrations and current JPA entities. |
| Membership/payment | Membership and payment/order state | Migrations; live payment behavior is provider/configuration dependent. |
| Documents/bank | Sensitive applicant document and bank data | Migrations and entities; purpose, access, retention and deletion require approval. |
| Daily promotions | Per-applicant/day claim, authorization and display state | V14 `V14__add_daily_promotional_delivery.sql`, table `affiliate_popup_daily`. |
| Password credentials/events | Optional credential and associated security-event persistence | V15 `V15__add_optional_applicant_password_credentials.sql`. |

Do not store actual applicant data, secrets, or production extracts in example fixtures or docs. Schema descriptions must be reconciled with SQL before making changes. See [database design](database-design.md) and [migration guide](database-migrations.md).
