# Database migrations

## Configuration

Database connection is supplied via `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`. MySQL is the expected database. Flyway is enabled, validates migration checksums, uses baseline version 9, and sets out-of-order execution to false. Hibernate `ddl-auto` is `none`.

## Current migration range

The checked-in history is V1–V15. Recent feature migrations:

| Version | File | Purpose |
|---|---|---|
| V14 | `V14__add_daily_promotional_delivery.sql` | Adds daily affiliate-promotion delivery state in `affiliate_popup_daily`. |
| V15 | `V15__add_optional_applicant_password_credentials.sql` | Adds applicant password-credential and security-event persistence. |

Run them only in Flyway order. Do not manually replay migrations, alter Flyway history to force a pass, or edit migrations already applied in an environment.

## Validation and recovery

Migration checks belong in a disposable/isolated MySQL fixture that matches the supported baseline. Confirm the exact JDBC target before testing. Production backup, migration approval, rollback/restore ownership, and recovery objectives must be established by the database owner. Do not reverse schema changes manually; use a reviewed forward migration or approved restore process.

No MySQL access or migration execution was performed for this documentation work. See [CI/CD handover](../11-deployment/ci-cd-handover.md).
