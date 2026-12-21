CREATE TABLE budgets (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT         NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    category_id BIGINT         NOT NULL REFERENCES categories (id) ON DELETE RESTRICT,
    budget_month DATE          NOT NULL CHECK (extract(day FROM budget_month) = 1),
    amount      NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ux_budgets_user_category_month UNIQUE (user_id, category_id, budget_month)
);

CREATE INDEX ix_budgets_user_id ON budgets (user_id);
CREATE INDEX ix_budgets_category ON budgets (category_id);
