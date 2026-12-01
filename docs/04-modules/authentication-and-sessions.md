# Authentication and sessions

## Authentication options in source

- OTP login and purpose-specific challenges.
- Google OAuth and account linking, when client and server provider settings are configured.
- Optional password creation, login, recovery, and change flows controlled by settings.

See [password management](password-management.md), [OTP verification](otp-verification.md), and the [API reference](../06-api/api-reference.md).

## Session behavior

The backend issues HTTP-only applicant/onboarding cookies. Source defaults include 30 minutes for the applicant session and 15 minutes for onboarding; deployed profile settings may differ. Password reset uses an HTTP-only `SameSite=Strict` cookie with a five-minute lifetime. Confirm secure-cookie, domain, SameSite, expiration, and credentialed CORS behavior in the target deployment before enabling cross-origin authentication.

Google/OTP provider operation and cross-site browser behavior are not runtime-verified here. Formal security review remains **NOT ASSESSED**; do not treat these implementation notes as security clearance.
