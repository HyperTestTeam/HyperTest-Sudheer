# Glossary

| Term | Definition in current source/docs |
|---|---|
| Applicant | A person with a registration record. Completion and account status are server-controlled. |
| Member / affiliate | UI and API terminology for an applicant whose membership state permits access. The eligibility policy requires management confirmation. |
| Applicant session | Server-issued HTTP-only cookie session. Current defaults are 30 minutes for the applicant cookie and 15 minutes for onboarding; verify profile settings before deployment. |
| Onboarding session | Restricted session used during registration and certain provider flows. It is not equivalent to an authenticated applicant session. |
| OTP | One-time code used for contact verification, login, registration, recovery, or account linking depending on challenge purpose. Delivery is configuration-dependent. |
| Password credential | Optional server-side applicant credential stored through the V15 schema. Feature availability is controlled by backend/frontend settings. |
| Daily promotion | A daily display claim/authorization/acknowledgement record. The current content is a frontend demonstration, not a live offer. |
| Affiliate ID / referral code | Identifiers exposed by membership APIs when the server's membership policy allows them. Their business use remains subject to approval. |
| Flyway migration | Ordered SQL change under `backend/src/main/resources/db/migration/`; current source contains V1 through V15. |
| Demonstration data | Static or sample content clearly distinguished from real inventory, clicks, commissions, earnings, or payouts. |

Use [feature traceability](../03-architecture/feature-traceability.md) for source/API mapping and [pending decisions](../02-requirements/pending-business-decisions.md) for unresolved policy terms.
