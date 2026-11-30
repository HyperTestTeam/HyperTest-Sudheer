# OTP verification and login

OTP flows are implemented in applicant verification and authentication controllers/services. They use purpose-scoped challenges for contact verification, login, account recovery/linking, or related onboarding operations. Exact routes are listed in the [API reference](../06-api/api-reference.md).

## Configuration

Delivery is conditional on `EMAIL_OTP_ENABLED`, `MOBILE_OTP_ENABLED`, SMTP configuration, and the OTP mock/delivery flags. `OTP_HASH_KEY` is a backend secret and must be provided through a secret store where required. Local mock behavior is not a production delivery mechanism.

Applicants use server-managed HTTP-only sessions after successful flows. Rate limits and challenge lifecycle are implementation details, not a substitute for an approved abuse-control/security assessment. Do not publish real OTPs or use production accounts for smoke testing.

Provider connectivity, deployed cookie/CORS behavior, and formal security posture were not tested here. Formal security review remains **NOT ASSESSED**.
