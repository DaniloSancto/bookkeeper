-- The merchant as the bank printed it (normalized), so its category can still be suggested after the user
-- renames the expense/income. Null on lines imported before this column existed.
ALTER TABLE statement_imported_lines
    ADD COLUMN merchant_key VARCHAR(255);
