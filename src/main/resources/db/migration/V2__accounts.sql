CREATE TABLE accounts (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT         NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    name            VARCHAR(100)   NOT NULL,
    type            VARCHAR(20)    NOT NULL CHECK (type IN ('CASH', 'BANK', 'CREDIT_CARD')),
    initial_balance NUMERIC(19, 2) NOT NULL DEFAULT 0,
    balance         NUMERIC(19, 2) NOT NULL DEFAULT 0,
    version         BIGINT         NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_accounts_balance CHECK (type = 'CREDIT_CARD' OR balance >= 0)
);

CREATE UNIQUE INDEX ux_accounts_user_name_lower ON accounts (user_id, lower(name));
CREATE INDEX ix_accounts_user_id ON accounts (user_id);
