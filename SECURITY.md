# Security

## Current assessment status

Formal security review is **NOT ASSESSED**. The trusted CSO launcher was unavailable during the prior review. No alternative scanner was run, no security clearance is claimed, and this document is not a vulnerability assessment.

## Reporting

Do not disclose vulnerabilities, credentials, OTPs, personal data, or exploit details in public issues or commits. Report concerns to the repository owner through the organization's approved private security-reporting channel. A dedicated contact or disclosure SLA has not been confirmed; obtain it from the repository owner rather than inventing one.

## Pending deployment blockers

- The supplied frontend (`https://hyper-test-sudheer.vercel.app`) and backend (`https://hypertest-sudheer-1.onrender.com`) origins are cross-site. Browser cookie behavior and credentialed API requests require deployment verification with final hostnames and HTTPS.
- CORS and custom-request-header behavior must be verified after the backend is deployed with the approved frontend origin.
- Render must be configured with `APP_CORS_ALLOWED_ORIGIN=https://hyper-test-sudheer.vercel.app` (or the exact approved origins). Wildcard patterns are not a substitute for deployment approval.
- SMTP delivery is a deployment blocker until Render has the approved `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_FROM`, and enabled email OTP flags. Real credentials must remain outside Git and Vite variables.
- Keep the existing `Secure` and `SameSite` cookie configuration unchanged until a security-approved same-site domain or deployment approach is in place.
- Authentication, registration, OTP, and password-reset flows remain unverified until the cross-origin browser preflight passes.

## Contributor handling

- Never commit real environment files, private keys, tokens, passwords, production data, or sensitive screenshots.
- Use only isolated synthetic fixtures for local tests. Do not include real applicant, bank, payment, or OTP data in examples.
- Do not copy secret values into documentation, issue reports, test output, or chat.
- Preserve the security behavior of session ownership, verification, consent, abuse controls, and payment verification.

See [security architecture](docs/08-security/security-architecture.md), [data protection](docs/08-security/data-protection.md), and [known issues](docs/12-project-status/known-issues.md). Their implementation descriptions do not imply that controls have been independently audited.
