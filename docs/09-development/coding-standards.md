# Coding standards

- Follow adjacent React component conventions (PascalCase components; camelCase functions and variables) and existing API clients/services.
- Follow the existing Java package and controller/service/repository conventions.
- Reuse existing validation, session, and error-handling helpers; preserve type safety.
- Keep changes surgical and update directly related documentation/tests.
- Use exact decimal arithmetic and server-authoritative state for money; preserve transaction/idempotency and authorization patterns.
- Keep migrations ordered and additive where possible. Do not edit an applied migration or enable ORM-driven schema changes.
- Preserve existing routes, PWA behavior/assets, onboarding, OTP, document, bank, and membership screens.
- Never hardcode secrets or include personal data in fixtures, screenshots, logs, or documentation.

See [CONTRIBUTING.md](../../CONTRIBUTING.md), [DESIGN.md](../../DESIGN.md), and the [database migration guide](../05-database/database-migrations.md).
