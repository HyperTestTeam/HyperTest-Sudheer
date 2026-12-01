# Non-functional requirements and verification status

The following are engineering considerations, not a claim of production compliance. Formal security review remains **NOT ASSESSED**.

| Topic | Source/design evidence | Not verified or still required |
|---|---|---|
| Runtime | Java 21, Spring Boot 4.1.2; React 19.3.1, Vite 8.3.6 | Hosting/runtime compatibility and supported version policy. |
| Persistence | MySQL, Flyway V1–V15, Hibernate schema changes disabled | Production backup, migration rehearsal, restore, monitoring. |
| Authentication | HTTP-only session cookies; OTP/password/Google flows in source | Deployed cookie/CORS behavior, provider security, session operations, abuse testing. |
| Configuration | Environment-driven database, OTP, Google, SMTP, Razorpay, document and bank settings | Secret-store mapping, rotation, least privilege and production values. |
| Privacy | Document, bank, and applicant data modules exist | Approved lawful purpose, collection minimization, retention/deletion, access audit. |
| Availability/recovery | Health endpoint at `/actuator/health` | SLOs, alerting, backup frequency, RTO/RPO and tested recovery. |
| Accessibility/performance | React interface and responsive styles exist | No conformance, load, or browser compatibility test was performed here. |
| Observability | Spring logging/health configuration exists | Production log retention, redaction, alerting and ownership. |

CI/CD, hosting and security control requirements are in [handover](../11-deployment/ci-cd-handover.md) and [SECURITY.md](../../SECURITY.md). Management-owned business decisions are tracked separately.
