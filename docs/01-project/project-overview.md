# Project overview

ZayloPe is a web SPA with a Spring Boot API and MySQL persistence. The repository currently implements applicant registration and contact verification; OTP and Google authentication; configuration-gated password flows; payment and membership modules; applicant profile endpoints; document/bank/admin modules; and an affiliate workspace with daily-promotion delivery state.

This is a description of source, not a release report. The documentation update did not build or run the application. Formal security review remains **NOT ASSESSED**. Product purpose, paid membership terms, eligibility, and affiliate economics remain **Pending Management Confirmation**.

## Capability status

| Capability | Source status | Qualification |
|---|---|---|
| Public pages and registration | Present | See the registration/API references; product wording still requires approval. |
| Email/mobile verification and OTP login | Present | Delivery providers and flags are environment-dependent. |
| Google OAuth and account linking | Present | Requires configured provider settings; not runtime-tested here. |
| Password create/login/recovery/change | Present behind feature configuration | Do not enable without approved policy and deployment settings. |
| Payment, membership, receipt | Backend/API and frontend code present | Live payment, business terms, and provider runtime are not verified here. |
| Applicant profile | Backend GET/PUT full-name endpoints present | A complete profile/contact-edit UX is not established. |
| Affiliate dashboard | Frontend workspace present | Catalog, promotions, and metrics include demo data; live attribution/commission/payout services are not confirmed. |
| Documents, bank details, admin | Backend modules/endpoints present | Product availability, authorization, privacy, and operations require confirmation. |

## Stack and entry points

Frontend: React 19.3.1, Vite 8.3.6, React Router 7.18.5. Backend: Java 21, Spring Boot 4.1.2, Maven Wrapper distribution 3.10.1. Database schema changes use Flyway V1–V15. See [architecture](../03-architecture/system-architecture.md), [API reference](../06-api/api-reference.md), and [implementation status](../12-project-status/implementation-status.md).
