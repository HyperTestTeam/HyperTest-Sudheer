# Data protection notes

The application source includes applicant, verification, document, bank-detail, authentication, payment and security-event data paths. Do not use production personal data in tests, screenshots, logs, reports, or examples.

## Configuration and operational controls

Environment-driven settings cover document upload enablement/storage/retention, document types and policy notices, bank encryption, OTP, database connectivity, payment credentials, and session cookies. Exact variable names are listed in [CI/CD handover](../11-deployment/ci-cd-handover.md); values must remain in an approved secret manager.

The repository does not establish a management-approved lawful purpose, collection minimum, retention schedule, deletion workflow, data-subject process, or authorized personnel roster. These remain **Pending Management Confirmation**. Do not infer policy from defaults or configuration names.

## Status

Formal security review is **NOT ASSESSED**. Production privacy/compliance, encryption key lifecycle, access audit, backup protection, and deletion behavior have not been independently verified. See [pending decisions](../02-requirements/pending-business-decisions.md) and [SECURITY.md](../../SECURITY.md).
