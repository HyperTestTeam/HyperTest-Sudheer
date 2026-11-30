# Applicant profile

The backend exposes a session-owned profile resource. The current controller reads a profile and updates the applicant's full name; it does not provide a general contact-change API.

## API

| Method | Path | Behavior |
|---|---|---|
| `GET` | `/api/v1/applicants/me/profile` | Read the authenticated applicant profile. |
| `PUT` | `/api/v1/applicants/me/profile` | Update the full name after server-side validation. |
| `GET` | `/api/v1/applicants/me/registration` | Read registration state through the registration-state controller. |
| `PUT` | `/api/v1/applicants/me/registration/profile` | Update the full name through the registration-state resource. |

Both profile and registration-state routes obtain the applicant identity from the server-validated session principal; clients do not choose an applicant id. Contact changes use the separate verification endpoints and must not be documented as available through profile editing.

## Implementation and tests

Backend sources: `applicant/ApplicantProfileController`, `ApplicantProfileService`, `ApplicantProfileResponse`, `registration/ApplicantRegistrationStateController`, and session principal/filter classes. Tests include `ApplicantProfileControllerTest` and `ApplicantProfileServiceTest`.

The affiliate account UI displays server-confirmed membership information and security/password status. Its copy says profile/contact editing requires a verified account-update workflow; do not claim that a complete profile-editing interface is available.

Business rules for profile fields, contact changes, and identity data are [Pending Management Confirmation](../02-requirements/pending-business-decisions.md). API behavior has not been runtime-tested in this documentation task.
