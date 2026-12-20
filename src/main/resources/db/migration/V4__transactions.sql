CREATE TABLE transactions (
    id                     BIGSERIAL PRIMARY KEY,
    user_id                BIGINT         NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    type                   VARCHAR(10)    NOT NULL CHECK (type IN ('INCOME', 'EXPENSE', 'TRANSFER')),
    account_id             BIGINT         NOT NULL REFERENCES accounts (id) ON DELETE RESTRICT,
    destination_account_id BIGINT         REFERENCES accounts (id) ON DELETE RESTRICT,
    category_id            BIGINT         REFERENCES categories (id) ON DELETE RESTRICT,
    amount                 NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    transaction_date       DATE           NOT NULL,
    description            VARCHAR(255),
    created_at             TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_transactions_shape CHECK (
        (type = 'TRANSFER' AND destination_account_id IS NOT NULL AND category_id IS NULL
            AND account_id <> destination_account_id)
        OR
        (type <> 'TRANSFER' AND destination_account_id IS NULL AND category_id IS NOT NULL)
    )
);

CREATE INDEX ix_transactions_user_date ON transactions (user_id, transaction_date DESC, id DESC);
CREATE INDEX ix_transactions_account ON transactions (account_id);
CREATE INDEX ix_transactions_destination_account ON transactions (destination_account_id);
CREATE INDEX ix_transactions_category ON transactions (category_id);
CREATE INDEX ix_transactions_user_type_date ON transactions (user_id, type, transaction_date);
