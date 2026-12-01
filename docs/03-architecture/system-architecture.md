# System architecture

## Overview

```text
Browser (React 19 / Vite SPA)
        | Axios, credentials, /api/v1
        v
Spring Boot 4 API (Java 21)
        | Spring Data JPA + Flyway
        v
MySQL
```

The browser app is under `frontend/`; the Spring application is under `backend/`. API requests are centralized in `frontend/src/Services/api.js`. Server modules follow controller/service/repository/entity patterns. Flyway SQL migrations under `backend/src/main/resources/db/migration/` are the schema history; current migration range is V1–V15. Hibernate `ddl-auto` is `none`.

## External integrations and boundaries

OTP delivery, Google OAuth, SMTP, Razorpay, document storage and bank-data encryption depend on environment configuration and provider availability. No live production integration was verified here. Client-side affiliate catalog and earnings are demo content; only server responses can establish persisted account/payment/membership state.

The local branch has incoming company changes related to Docker, environment templates, API URL and CORS/security. Do not treat hosting configuration as final until these changes are integrated and reviewed. See [CI/CD handover](../11-deployment/ci-cd-handover.md), [API reference](../06-api/api-reference.md), and [database design](../05-database/database-design.md).
