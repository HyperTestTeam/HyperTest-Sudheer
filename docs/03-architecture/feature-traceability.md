# Feature traceability

This is a source map, not a test report. “Implemented in source” means code/configuration exists; this documentation task did not build, run, or validate the application. Runtime/provider and management status are separate.

| Feature | Frontend/source | Backend/API | Schema/test evidence | Boundary |
|---|---|---|---|---|
| Registration | `frontend/src/Pages/Register/` | `ApplicantController`: `POST /api/v1/applicants/register`; state `GET /api/v1/applicants/me/registration`; profile `PUT /api/v1/applicants/me/registration/profile`; submit `POST /api/v1/applicants/me/submit` | Applicant/registration migrations V1 onward; `ApplicantControllerTest`, `ApplicantRegistrationWriterTest` | Contact/provider and business requirements remain configuration/approval dependent. |
| Contact verification | `frontend/src/Pages/Register/` | `ApplicantVerificationController`: `/api/v1/applicants/me/verification/{status,switch,mobile/send,mobile,mobile/verify,email/send,email,email/verify}` | V2, V7, V9, V12; verification and OTP tests | Delivery availability depends on environment/provider. |
| OTP login and recovery | `frontend/src/Pages/Login/` | `ApplicantLoginController`: `/api/v1/auth/{login/otp/request,login/otp/verify,recovery/otp/request,recovery/otp/verify,registration/otp/request,registration/otp/verify,session,me,logout,logout-all}` | V4, V9, V12; auth/OTP tests | Database-backed suites need an isolated MySQL fixture. |
| Google OAuth | Login/profile completion UI | `GoogleAuthController`: `/api/v1/auth/google`, `/onboarding`, `/complete-profile`, `/link/send-otp`, `/link/verify`, `/cancel` | V11–V12; Google/auth tests | Requires configured Google credentials and a valid provider flow; not runtime-verified here. |
| Password creation/login/recovery/change | `Pages/CreatePassword/`, `Pages/PasswordRecovery/`, `features/auth/` | Controllers under `/api/v1/applicants/me/password`, `/api/v1/auth/password`, and `/api/v1/auth/password/reset`; change uses `/api/v1/applicants/me/password/change` | V15; credential/auth tests | Gated by frontend/backend feature settings; production activation requires approval. |
| Applicant profile | `features/affiliate/pages/MyAccountPage.jsx` and shared account UI | `GET`/`PUT /api/v1/applicants/me/profile` | `ApplicantProfileControllerTest`, `ApplicantProfileServiceTest` | Backend endpoint exists; profile-edit UX coverage is limited. |
| Payment | Registration/payment UI | `ApplicantPaymentController`: `/api/v1/applicants/me/payments/{create-order,verify,status}`; Razorpay webhook `/api/v1/webhooks/razorpay` | V10 onward; payment tests | Provider credentials, amount/terms, webhook setup, and runtime validation are outstanding. |
| Membership | Welcome/affiliate account UI | `ApplicantMembershipController`: `GET /api/v1/applicants/me/membership`, `POST .../activate`, `GET .../status` | V10 onward; membership tests | Activation/eligibility behavior is implementation, not business approval. |
| Daily promotions | `features/affiliate/components/dashboard/DailyPromotion.jsx`; static promotion content | `POST /api/v1/applicants/me/promotions/daily/{claim,authorize,displayed}` | V14 table `affiliate_popup_daily`; `DailyPromotion*Test` | Promotion content is local demonstration content; persistent delivery state is server-side. |
| Documents/bank/admin | Existing account/admin UI and backend modules | `/api/v1/applicants/me/documents`, `/bank-details`, `/api/v1/admin/*` | V5 and later schema; corresponding module tests | Storage/privacy/role policy and production operations remain unconfirmed. |

## Migration trace

- V1–V13 establish applicant, verification, session, document, payment, membership, Google identity, and hardening schema.
- [V14](../../backend/src/main/resources/db/migration/V14__add_daily_promotional_delivery.sql) creates `affiliate_popup_daily`.
- [V15](../../backend/src/main/resources/db/migration/V15__add_optional_applicant_password_credentials.sql) creates `applicant_password_credentials` and `applicant_security_events`.
- V14 must remain before V15 in the migration history; Flyway `out-of-order=false`.

Related references: [API](../06-api/api-reference.md), [database migrations](../05-database/database-migrations.md), [testing guide](../10-testing/testing-guide.md), [pending decisions](../02-requirements/pending-business-decisions.md).
