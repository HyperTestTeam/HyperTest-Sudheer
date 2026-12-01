# Implementation status

This status describes repository evidence, not release readiness. Documentation updates did not run application tests, access MySQL, deploy, or perform a formal security audit.

| Area | Source status | Qualification |
|---|---|---|
| React SPA | Present; React 19.3.1, Vite 8.3.6, Router 7.18.5 | Lint/build not run as part of this documentation task. |
| Spring API | Present; Java 21, Spring Boot 4.1.2, Maven Wrapper 3.10.1 | Test/runtime status not established here. |
| Registration/verification/OTP | Source flows present | Delivery and behavior depend on provider/profile settings. |
| Google/password auth | Source flows present | Configuration-gated; deployed behavior unverified. |
| Applicant profile | Backend profile API present | Scope is limited to implemented controller fields. |
| Payment/membership | Backend and frontend modules present | Live provider, approved terms and settlement not verified. |
| Affiliate | Workspace and daily delivery-state implementation present | Catalog/earnings remain demo; live commission/payout not established. |
| Database | Flyway migrations V1–V15 present | No database validation was run here. |
| Deployment | Incoming company deployment changes exist remotely | Not integrated; actual host configuration unverified. |
| Security | **NOT ASSESSED** | CSO trusted launcher unavailable; no formal clearance. |

Management decisions are recorded in [pending decisions](../02-requirements/pending-business-decisions.md). Detailed source map: [feature traceability](../03-architecture/feature-traceability.md).
