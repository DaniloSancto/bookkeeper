ALTER TABLE expenses
    RENAME COLUMN payment_date TO paid_at;

ALTER TABLE expenses
    ALTER COLUMN paid_at TYPE TIMESTAMP;
