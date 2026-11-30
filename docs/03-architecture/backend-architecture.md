# Backend architecture

The backend is a Java 21 Spring Boot 4.1.2 application built with the Maven Wrapper (distribution 3.10.1). Source, tests, resources and SQL migrations live under `backend/src/`.

## Application layers

The REST controllers expose versioned `/api/v1` endpoints; services implement domain workflows; repositories use Spring Data JPA; entities and DTOs represent persistence and transport shapes. Spring Security/session services mediate applicant and administrative access. See [API reference](../06-api/api-reference.md) and [feature traceability](feature-traceability.md) for specific routes and classes.

## Persistence and runtime

MySQL is configured through `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`. Flyway is enabled, validates migrations, uses baseline version 9, and disallows out-of-order migrations. Schema history is V1–V15. Hibernate `ddl-auto=none`; do not use Hibernate to mutate a deployed schema. Default server port is 8080 (`SERVER_PORT` can override); health check is `/actuator/health`.

OTP, Google OAuth, SMTP, Razorpay, document storage and bank encryption depend on environment configuration. This page does not certify external connectivity, production security, or test status.
