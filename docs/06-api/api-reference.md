# API reference

The backend routes are versioned under `/api/v1`. Confirm request/response DTOs and HTTP methods in the controller before integrating; this page summarizes verified route families rather than duplicating every schema. The frontend Axios client is in `frontend/src/Services/api.js`, uses `withCredentials`, sends `X-Zaylope-Request`, and expects `VITE_API_BASE_URL` to include the `/api/v1` prefix.

## Applicant registration and verification

| Route | Purpose |
|---|---|
| `/api/v1/applicants/register` | Create/register an applicant. |
| `GET /api/v1/applicants/me/registration` | Read the authenticated applicant's registration state. |
| `PUT /api/v1/applicants/me/registration/profile` | Update the supported profile field through the registration-state resource. |
| `/api/v1/applicants/me/submit` | Submit applicant registration. |
| `/api/v1/applicants/me/verification/...` | Contact verification, resend, and status operations. |
| `/api/v1/applicants/me/profile` | Read or update applicant profile fields supported by the controller. |

## Authentication and password

| Route | Purpose |
|---|---|
| `/api/v1/auth/...` | OTP authentication, session, logout, and Google OAuth/account-linking operations. |
| `/api/v1/auth/password` | Password authentication operations. |
| `/api/v1/applicants/me/password` | Authenticated applicant password creation/management operations. |
| `/api/v1/applicants/me/password/change` | Change the authenticated applicant's password. |

Password creation, login and recovery are configuration-gated. Exact method/path pairs are listed in [password management](../04-modules/password-management.md). The route families above are not a complete OpenAPI schema.

## Membership, payment and promotions

| Route | Purpose |
|---|---|
| `/api/v1/applicants/me/membership` | Current applicant membership state. |
| `/api/v1/applicants/me/payments/...` | Applicant payment/order/verification-related operations. |
| `POST /api/v1/applicants/me/promotions/daily/claim` | Claim a daily promotion. |
| `POST /api/v1/applicants/me/promotions/daily/authorize` | Authorize a daily promotion interaction. |
| `POST /api/v1/applicants/me/promotions/daily/displayed` | Acknowledge display. |

Daily-promotion content and affiliate catalog/earnings views are not evidence of live offers or commissions. Membership and payment decisions must use backend state; live provider behavior was not verified here.

## Deployment and authentication notes

Backend default port is 8080 (`SERVER_PORT`); health endpoint is `/actuator/health`. Credentialed cross-origin behavior depends on `APP_CORS_ALLOWED_ORIGIN`, cookies and browser policy. The incoming company CORS/API changes are not yet integrated on this branch. See [handover](../11-deployment/ci-cd-handover.md), [feature traceability](../03-architecture/feature-traceability.md), and [API error codes](error-codes.md).
