# finance-tracker-api

[![CI](https://github.com/ejctecco/finance-tracker-api/actions/workflows/ci.yml/badge.svg)](https://github.com/ejctecco/finance-tracker-api/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

A multi-user personal finance REST API. Track accounts, income and expenses, transfers between accounts, monthly budgets, and get report data ready for charts. Every balance is kept consistent under concurrent writes.

## Features

- **Accounts**: cash, bank and credit card accounts with an initial balance. Cash and bank balances can never go negative; credit cards can.
- **Movements**: income and expenses, with categories, dates and descriptions.
- **Transfers**: move money between two of your accounts in a single atomic operation.
- **Budgets**: a monthly spending limit per expense category, with `spent`, `remaining` and `percentUsed`.
- **Reports**: expenses by category for a month, and a month-by-month income/expense/net summary (ready for charts).
- **Multi-user, isolated data**: each user sees only their own data. Other users' resources return `404`.
- **Auth**: register and log in to get a JWT Bearer token (HS256).
- **Docs**: OpenAPI 3 spec and Swagger UI.

## Tech stack

- Java 21, Spring Boot 3.5 (Web MVC, Data JPA, Security, Validation, Actuator)
- PostgreSQL 16, Flyway migrations, Hibernate `ddl-auto=validate`
- JWT with jjwt 0.12, BCrypt password hashing
- springdoc-openapi 2.8 (Swagger UI)
- JUnit 5, Mockito, AssertJ, Testcontainers
- Maven Wrapper, GitHub Actions CI

## Architecture

The code is organized **by feature**. Each package owns its entity, repository, service, controller, mapper and DTOs. Cross-cutting concerns (errors, security, web helpers, configuration) live in `common/` and `config/`.

```
src/main/java/com/ejctecco/finance/
├── FinanceApplication.java
├── account/        accounts, balance updates; overdraft/ holds the overdraft policies
├── auth/           register/login, JWT service and filter, events
├── budget/         monthly budgets with spent / remaining / percentUsed
├── category/       categories and the default-category seeder
├── common/         ProblemDetail error handling, web helpers, current user
├── config/         security, OpenAPI, CORS, JWT properties, clock
├── report/         aggregate queries (JdbcClient)
├── transaction/    movements, transfers, listing; strategy/ holds balance effects
└── user/           user entity and repository
```

### Data model

The schema is managed by Flyway (`src/main/resources/db/migration`, `V1` to `V5`).

```mermaid
erDiagram
    USERS ||--o{ ACCOUNTS : owns
    USERS ||--o{ CATEGORIES : owns
    USERS ||--o{ TRANSACTIONS : owns
    USERS ||--o{ BUDGETS : owns
    ACCOUNTS ||--o{ TRANSACTIONS : "account_id (source)"
    ACCOUNTS |o--o{ TRANSACTIONS : "destination_account_id (transfers)"
    CATEGORIES |o--o{ TRANSACTIONS : "category_id (income/expense)"
    CATEGORIES ||--o{ BUDGETS : "category_id"

    USERS {
        bigint id PK
        varchar email "unique, case-insensitive"
        varchar password_hash
    }
    ACCOUNTS {
        bigint id PK
        bigint user_id FK
        varchar name "unique per user, case-insensitive"
        varchar type "CASH, BANK, CREDIT_CARD"
        numeric initial_balance
        numeric balance "CHECK balance >= 0 unless CREDIT_CARD"
        bigint version "optimistic lock"
    }
    CATEGORIES {
        bigint id PK
        bigint user_id FK
        varchar name "unique per user and type"
        varchar type "INCOME, EXPENSE"
    }
    TRANSACTIONS {
        bigint id PK
        bigint user_id FK
        varchar type "INCOME, EXPENSE, TRANSFER"
        bigint account_id FK
        bigint destination_account_id FK "transfers only"
        bigint category_id FK "income/expense only"
        numeric amount "CHECK amount > 0"
        date transaction_date
        varchar description
    }
    BUDGETS {
        bigint id PK
        bigint user_id FK
        bigint category_id FK
        date budget_month "always the 1st of the month"
        numeric amount "CHECK amount > 0"
    }
```

### Creating a movement

Every write runs in one database transaction: lock the accounts, compute the balance effects with the strategy for the type, check the overdraft policy, then save.

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Ctrl as TransactionController
    participant Svc as TransactionService
    participant DB as PostgreSQL
    participant Strat as TransactionStrategyRegistry
    participant Bal as AccountBalanceService
    participant Pol as OverdraftPolicyResolver

    Client->>Ctrl: POST /api/transactions (Bearer token)
    Ctrl->>Svc: create(userId from token, request)
    Svc->>DB: SELECT ... FOR UPDATE on the accounts, ordered by id
    Svc->>Strat: effects for the transaction type
    Strat-->>Svc: List of BalanceEffect (signed deltas per account)
    Svc->>Bal: applyDeltas(net delta per account)
    Bal->>Pol: check(account, new balance)
    Note over Bal,Pol: InsufficientFundsException (422) rolls everything back
    Bal-->>Svc: balances updated
    Svc->>DB: INSERT transaction and UPDATE accounts (version checked)
    Svc-->>Ctrl: Transaction
    Ctrl-->>Client: 201 TransactionResponse
```

## Design patterns

| Pattern | Where | Problem it solves | Why not a simpler option |
|---|---|---|---|
| **Strategy** | `transaction/strategy/`: `TransactionStrategy`, `IncomeStrategy`, `ExpenseStrategy`, `TransferStrategy`, resolved by `TransactionStrategyRegistry` | Each type changes balances differently: one account for income and expense, two accounts for transfers. Create, update and delete all need the same logic. | An `if/switch` on the type in the service mixes balance rules into the orchestration and grows with every type. With strategies, the service only aggregates `BalanceEffect`s, and a new type is a new class. The registry fails at startup if a type has no strategy. |
| **Policy** (+ **Null Object**) | `account/overdraft/`: `OverdraftPolicy`, `NoOverdraftPolicy` (CASH, BANK), `AllowOverdraftPolicy` (CREDIT_CARD, no-op), `OverdraftPolicyResolver` | Whether a balance may go negative depends on the account type. | A flag on the account or `if (type == CREDIT_CARD)` checks spread across services. The no-op `AllowOverdraftPolicy` removes null checks: every type always has a policy, and the resolver fails at startup if one is missing. |
| **Observer** | `auth/events/UserRegisteredEvent` published by `AuthService`; `category/DefaultCategorySeeder` listens with `@EventListener` | Registering a user must create the default categories, but `auth` must not depend on `category`. | A direct call from `AuthService` to `CategoryService` couples the two modules. The listener is synchronous and runs in the registration transaction, so if seeding fails, the user is not created either. |
| **DTO + Mapper** | `*/dto/` records and `*Mapper` classes (e.g. `TransactionMapper`, `AccountMapper`) | Entities must not leak into the API. Internal fields (`version`, `userId`) stay hidden, and amounts are formatted consistently. | Returning JPA entities exposes internals, can trigger lazy-loading problems during serialization, and ties the API contract to the schema. Records make each contract explicit and validated at the edge. |
| **Chain of Responsibility** | Spring Security filter chain: `JwtAuthenticationFilter` runs before `UsernamePasswordAuthenticationFilter` (`config/SecurityConfig`). `GlobalExceptionHandler` (`@RestControllerAdvice`) maps every exception to a `ProblemDetail`. | Each request goes through a sequence of checks, and every error must have the same format. | Checking the token in each controller duplicates code and can miss an endpoint. The advice is a single centralized handler rather than a true chain; it is listed here because it completes the same error-handling pipeline. |

The strategy interface:

```java
public interface TransactionStrategy {
    TransactionType type();
    List<BalanceEffect> effects(Transaction t);
}
```

`BalanceEffect` is a record: `(Account account, BigDecimal delta)`.

## Key design decisions

- **A transfer is one row.** A `TRANSFER` row stores the source in `account_id` and the destination in `destination_account_id`. Filtering by account matches either side.
- **Balances are persisted, not computed on read.** `accounts.balance` changes in the same database transaction as the movement. Each write locks the involved accounts with `SELECT ... FOR UPDATE`, in id order, which prevents deadlocks between crossed transfers. The `@Version` column on accounts is a safety net against lost updates.
- **Updates and deletes use net effects.** The effects of the old version are negated and the effects of the new version are added, aggregated per account. The overdraft policy is checked once, against the final balance.
- **Other users' resources return `404`, never `403`.** The user id always comes from the token. A resource that belongs to someone else is indistinguishable from one that does not exist.
- **Errors use ProblemDetail** (RFC 9457, the successor of RFC 7807). Validation errors add an `errors` array with `field` and `message`. Internal details such as SQL constraint names are never returned.
- **Money is `NUMERIC(19,2)` in the database and `BigDecimal` with scale 2 in Java.** Amounts are serialized as plain JSON numbers (for example `42.50`, never `4.25E+1`). Input must be at least `0.01` and have at most 2 decimals.
- **Single currency.** There is no currency field. All amounts share one implicit currency.
- **Pagination is bounded.** `page >= 0` and `1 <= size <= 100`. Anything outside that range returns `400`.
- **Concurrent edits return `409`.** If a lock or version conflict happens, or a transaction changed while it was being edited, the API returns `409 Concurrent modification, please retry`. The client should re-read and retry.
- **Dates are `YYYY-MM-DD`**, and future dates are allowed. Timestamps are UTC. The clock is injectable, which makes time-dependent tests deterministic.

## Getting started

### Prerequisites

- JDK 21 or newer
- Docker (for PostgreSQL and for the integration tests)
- Git

The Maven Wrapper is included, so you do not need to install Maven.

### 1. Clone and configure

```bash
git clone https://github.com/ejctecco/finance-tracker-api.git
cd finance-tracker-api
cp .env.example .env
```

Set `JWT_SECRET` in `.env` to a random value of at least 32 bytes:

```bash
openssl rand -base64 48
```

On PowerShell, use this instead:

```powershell
Copy-Item .env.example .env
$bytes = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
[Convert]::ToBase64String($bytes)   # paste the output into JWT_SECRET in .env
```

`.env` is ignored by git. Never commit it.

### 2. Start PostgreSQL

```bash
docker compose up -d
docker compose ps    # wait until the postgres service is "healthy"
```

The database is published on `127.0.0.1` only.

### 3. Run the application

Spring Boot does not read `.env` by itself. Export the variables into your shell first.

**bash:**

```bash
set -a; source .env; set +a
./mvnw spring-boot:run
```

**PowerShell:**

```powershell
Get-Content .env | Where-Object { $_ -match "^[A-Z_]+=" } | ForEach-Object {
    $name, $value = $_ -split "=", 2
    Set-Item -Path "env:$name" -Value $value
}
.\mvnw.cmd spring-boot:run
```

Flyway applies the migrations on startup. The API listens on **http://localhost:8080**.

### 4. Explore the API

Open **http://localhost:8080/swagger-ui.html**.

1. Call `POST /api/auth/login` and copy the `accessToken` value from the response.
2. Click **Authorize** at the top of the page and paste the token. Do not add the `Bearer ` prefix; Swagger adds it.
3. Call any protected endpoint.

## Configuration

| Variable | Required | Default | Description |
|---|---|---|---|
| `DB_URL` | Yes | none | JDBC URL, for example `jdbc:postgresql://localhost:5432/finance`. |
| `DB_USER` | Yes | none | Database user. |
| `DB_PASSWORD` | Yes | none | Database password. |
| `JWT_SECRET` | Yes | none | HMAC secret for HS256, at least 32 bytes. The app refuses to start if it is missing or too short. |
| `JWT_EXPIRATION_MINUTES` | No | `60` | Lifetime of access tokens, in minutes. |
| `CORS_ALLOWED_ORIGINS` | No | `http://localhost:3000` | Comma-separated list of allowed browser origins. |
| `DB_NAME` | Docker only | `finance` | Database name created by `docker-compose.yml`. The app does not read it. |
| `DB_PORT` | Docker only | `5432` | Host port published by `docker-compose.yml`. If you change it, update `DB_URL` too. |

The server port is the Spring Boot default, `8080`.

## API overview

All endpoints except `/api/auth/**`, the Swagger UI, `/v3/api-docs/**` and `/actuator/health` require `Authorization: Bearer <token>`.

| Method | Path | Description | Success |
|---|---|---|---|
| POST | `/api/auth/register` | Register a user. Default categories are created. | `201` |
| POST | `/api/auth/login` | Log in and get an access token. | `200` |
| POST | `/api/accounts` | Create an account (`CASH`, `BANK` or `CREDIT_CARD`). | `201` |
| GET | `/api/accounts` | List your accounts, sorted by name. | `200` |
| GET | `/api/accounts/{id}` | Get one account. | `200` |
| PUT | `/api/accounts/{id}` | Rename an account. | `200` |
| DELETE | `/api/accounts/{id}` | Delete an account. Returns `409` if it has transactions. | `204` |
| POST | `/api/categories` | Create a category (`INCOME` or `EXPENSE`). | `201` |
| GET | `/api/categories?type=` | List categories, optionally filtered by type. | `200` |
| GET | `/api/categories/{id}` | Get one category. | `200` |
| PUT | `/api/categories/{id}` | Rename a category. | `200` |
| DELETE | `/api/categories/{id}` | Delete a category. Returns `409` if it is in use. | `204` |
| POST | `/api/transactions` | Create an income or expense movement. | `201` |
| GET | `/api/transactions` | List movements with filters and pagination. | `200` |
| GET | `/api/transactions/{id}` | Get one movement. | `200` |
| PUT | `/api/transactions/{id}` | Edit a movement. | `200` |
| DELETE | `/api/transactions/{id}` | Delete a movement and reverse its effect on balances. | `204` |
| POST | `/api/transfers` | Transfer between two of your accounts. | `201` |
| POST | `/api/budgets` | Create a monthly budget for an expense category. | `201` |
| GET | `/api/budgets?month=YYYY-MM` | List budgets for a month, with spent, remaining and percent used. | `200` |
| PUT | `/api/budgets/{id}` | Change a budget amount. | `200` |
| DELETE | `/api/budgets/{id}` | Delete a budget. | `204` |
| GET | `/api/reports/expenses-by-category?month=YYYY-MM` | Expenses per category for a month, highest first. | `200` |
| GET | `/api/reports/monthly-summary?from=YYYY-MM&to=YYYY-MM` | Income, expense and net per month. Ranges up to 24 months. | `200` |
| GET | `/actuator/health` | Health check. | `200` |

### Listing and pagination

`GET /api/transactions` accepts these optional filters: `accountId`, `categoryId`, `type` (`INCOME`, `EXPENSE`, `TRANSFER`), `from` and `to` (both inclusive, `YYYY-MM-DD`). It also accepts `page` (default `0`) and `size` (default `20`, maximum `100`). Results are sorted by date, newest first. Lists are returned as:

```json
{ "content": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0 }
```

### Errors

| Status | When |
|---|---|
| `400` | Validation failed, malformed body, invalid parameter, wrong category type, source equal to destination, `from` after `to`, range over 24 months. |
| `401` | Missing, invalid or expired token, or wrong credentials on login. |
| `404` | The resource does not exist or belongs to another user. |
| `409` | Duplicate name, resource in use, or concurrent modification (retry). |
| `422` | Business rule violated, for example insufficient funds in a cash or bank account. |
| `500` | Unexpected error. The response contains no internal details. |

### End-to-end example

The steps below use `curl` and `jq`. The sample responses are illustrative.

**1. Register**

```bash
curl -s -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"jane@example.com","password":"Password123!"}'
```

```json
{ "id": 1, "email": "jane@example.com" }
```

**2. Log in and save the token**

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"jane@example.com","password":"Password123!"}' | jq -r .accessToken)
```

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIiwiZW1haWwiOiJqYW5lQGV4YW1wbGUuY29tIn0.<signature>",
  "tokenType": "Bearer",
  "expiresIn": 3600
}
```

On PowerShell: `$token = (Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/auth/login -ContentType 'application/json' -Body '{"email":"jane@example.com","password":"Password123!"}').accessToken`

**3. Create a bank account**

```bash
curl -s -X POST http://localhost:8080/api/accounts \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"Checking","type":"BANK","initialBalance":1000.00}'
```

```json
{
  "id": 1,
  "name": "Checking",
  "type": "BANK",
  "balance": 1000.00,
  "initialBalance": 1000.00,
  "createdAt": "2026-12-20T18:04:11.532Z"
}
```

**4. Find the seeded "Food" category**

New users start with default categories, so look up the id:

```bash
curl -s "http://localhost:8080/api/categories?type=EXPENSE" -H "Authorization: Bearer $TOKEN"
```

```json
[
  { "id": 1, "name": "Food", "type": "EXPENSE" },
  { "id": 2, "name": "Health", "type": "EXPENSE" }
]
```

**5. Record an expense**

```bash
curl -s -X POST http://localhost:8080/api/transactions \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"type":"EXPENSE","accountId":1,"amount":42.50,"date":"2026-12-18","categoryId":1,"description":"Groceries"}'
```

```json
{
  "id": 1,
  "type": "EXPENSE",
  "accountId": 1,
  "destinationAccountId": null,
  "categoryId": 1,
  "categoryName": "Food",
  "amount": 42.50,
  "date": "2026-12-18",
  "description": "Groceries",
  "createdAt": "2026-12-20T18:05:02.214Z"
}
```

The account balance is now `957.50`.

**6. Check the expenses report**

```bash
curl -s "http://localhost:8080/api/reports/expenses-by-category?month=2026-12" -H "Authorization: Bearer $TOKEN"
```

```json
[
  { "categoryId": 1, "categoryName": "Food", "total": 42.50 }
]
```

**Error example: insufficient funds**

Spending more than a bank account holds returns `422`:

```json
{
  "type": "about:blank",
  "title": "Unprocessable Entity",
  "status": 422,
  "detail": "Insufficient funds in account 1",
  "instance": "/api/transactions"
}
```

## Testing

```bash
./mvnw verify          # bash
.\mvnw.cmd verify      # PowerShell
```

The build runs two kinds of tests:

- **Unit tests** (`*Test`, run by Surefire): strategies, overdraft policies, the budget calculator, the JWT service, the report period rules.
- **Integration tests** (`*IT`, run by Failsafe): they start the application with a real PostgreSQL 16 container through Testcontainers, so **Docker must be running**. Each test truncates the tables first.

There are about 200 test methods in total. The most important ones:

- `AccountBalanceConcurrencyIT`: concurrent expenses and incomes on the same account keep the exact balance. Crossed transfers do not deadlock. Concurrent overdrafts never leave a cash or bank account negative.
- `TransactionConcurrentUpdateIT`: concurrent moves of a transaction between accounts answer `200` or `409`, and balances stay consistent.
- `BalanceInvariantIT`: after every step of a mixed sequence of operations, each balance equals the initial balance plus the net effect of its movements.
- `TenantIsolationIT`: a user cannot read, change, delete or report on another user's accounts, categories, movements or budgets. Those requests return `404`.
- `EndToEndFlowIT`: the full flow from registration to reports, with exact amounts at each step.
- `OpenApiIT`: the OpenAPI document and Swagger UI are reachable and public.

The CI workflow (`.github/workflows/ci.yml`) runs `./mvnw -B verify` on pushes to `main` and on pull requests targeting `main`, and uploads the test reports as an artifact.

## Project structure

```
finance-tracker-api/
├── .github/workflows/ci.yml          CI: build and test on push and pull request
├── docker-compose.yml                PostgreSQL 16 for local development
├── .env.example                      environment variables template
├── pom.xml
├── src/main/java/com/ejctecco/finance/   application code (see Architecture)
├── src/main/resources/
│   ├── application.yml
│   └── db/migration/                 Flyway migrations V1 to V5
└── src/test/java/com/ejctecco/finance/   unit (*Test) and integration (*IT) tests
```

## Roadmap

- React frontend
- Refresh tokens
- Recurring transactions
- Multi-currency support
- CSV import
- Deployment

## License

Distributed under the MIT License. See [LICENSE](LICENSE).
