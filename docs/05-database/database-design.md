# Database design

The application uses MySQL with Spring Data JPA. Flyway SQL migrations under `backend/src/main/resources/db/migration/` are the schema source of truth. Current migrations run from V1 through V15. Hibernate schema mutation is disabled (`ddl-auto=none`).

## Migration policy and current additions

Flyway validates on migrate, uses baseline version 9, and disallows out-of-order migrations. V14 adds `affiliate_popup_daily` for per-applicant daily promotion delivery state. V15 adds `applicant_password_credentials` and `applicant_security_events` for optional password credentials and related security events. Preserve the existing migration sequence; do not edit an applied migration or enable automatic Hibernate DDL.

## Safe validation

Use an explicitly isolated MySQL instance/schema for migration or integration testing. Verify the JDBC target before any database operation. Never use a shared/populated application database as a test fixture. No database was accessed for the documentation changes.

See [migration reference](database-migrations.md), [data dictionary](data-dictionary.md), and [deployment handover](../11-deployment/ci-cd-handover.md).
