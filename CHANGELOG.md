# Changelog

## [0.1.0] - 2026-12-20

First release of the personal finance REST API.

### Added

- Registration and login with JWT Bearer tokens (HS256); default categories are created on registration.
- Accounts (`CASH`, `BANK`, `CREDIT_CARD`) with an initial balance. Cash and bank balances cannot go negative.
- Income and expense movements with categories, dates and descriptions.
- Transfers between two accounts, stored as a single atomic movement.
- Movement listing with filters (account, category, type, date range) and pagination.
- Monthly budgets per expense category, with spent, remaining and percent used.
- Reports: expenses by category for a month, and a monthly income/expense/net summary.
- Per-user data isolation: other users' resources return `404`.
- Consistent balances under concurrent writes (pessimistic locking and optimistic versioning).
- Errors as RFC 9457 `ProblemDetail` responses.
- OpenAPI 3 documentation and Swagger UI.
- Health endpoint at `/actuator/health`.
- Unit and integration test suite (Testcontainers) and a GitHub Actions CI workflow.
