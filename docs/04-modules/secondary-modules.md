# Secondary backend modules

The repository also contains source modules for document handling, bank details, administration, affiliate identifiers and operational workflows. Their presence does not establish that the corresponding product capability is enabled, approved, or production-ready.

## Sensitive-data boundaries

Document uploads, bank details, and administrative endpoints require explicit confirmation of authorization, collection purpose, storage, encryption, retention/deletion, audit access and operational ownership. Never use real personal data in reusable fixtures, screenshots, logs, or documentation.

## Affiliate-related modules

Daily promotion state is persisted by the backend and described in [daily promotions](daily-promotions.md); the related schema is V14. Frontend campaign/catalog/earnings content remains demonstration content unless management and technical evidence establish otherwise. No live commission ledger or payout behavior is asserted here.

See [pending decisions](../02-requirements/pending-business-decisions.md), [security architecture](../08-security/security-architecture.md), and [feature traceability](../03-architecture/feature-traceability.md).
