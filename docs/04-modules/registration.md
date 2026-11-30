# Applicant registration

Registration is implemented through applicant registration, registration-state, submission, and verification APIs. The frontend routes and form components are listed in [feature traceability](../03-architecture/feature-traceability.md).

## Flow

1. Create an applicant registration.
2. Read or update the current applicant's registration state.
3. Complete required contact-verification steps using the configured OTP delivery path.
4. Submit the registration and use server responses to determine subsequent access.

The exact required fields, eligibility policy, review time, approval criteria, and membership consequences require management confirmation. Do not imply that submission guarantees approval or membership. Provider configuration and runtime behavior are unverified in this documentation-only task.

See [OTP verification](otp-verification.md), [API reference](../06-api/api-reference.md), and [pending decisions](../02-requirements/pending-business-decisions.md).
