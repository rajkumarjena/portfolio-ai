-- SHARE_V4 #1/#4: one-time data fix for Share Holding Configuration.
-- Investor names change from free text to a client id (you or a family member).
--
-- WHEN TO RUN
--   Run this script ONE time, BEFORE deploying the new code, on an existing
--   SHARE_V3 database where share_demat_investor already exists.
--   Skip it on a fresh database (the new code creates client_id itself).
--
-- HOW TO RUN (SQLite)
--   1. Stop the application.
--   2. Make a safe copy of portfolio.db.
--   3. Run:
--        sqlite3 "$HOME/portfolio.db" < share-configuraiton_fix.sql
--   4. Read the SELECT output at the end. It shows any investor row that could
--      not be matched to a client name. Fix those rows with the UPDATE example
--      below, then check again.
--   5. Start the new code. Hibernate now finds client_id and keeps it.
--
-- NOTES
--   * The old name column is kept for audit. The new code does not read or
--     write it. After you verify the data you can remove it with:
--         ALTER TABLE share_demat_investor DROP COLUMN name;
--   * The match uses the owner client and their family members only, with a
--     trimmed, case-insensitive name compare.
--   * This script is for this deployment only. Do not run it a second time.

BEGIN TRANSACTION;

ALTER TABLE share_demat_investor ADD COLUMN client_id INTEGER;

UPDATE share_demat_investor
SET client_id = (
    SELECT c.id
    FROM share_demat_account sda
    JOIN client c ON (
        c.id = sda.client_id
        OR EXISTS (
            SELECT 1
            FROM client_family_member fm
            WHERE fm.client_id = sda.client_id
              AND fm.member_client_id = c.id
        )
    )
    WHERE sda.id = share_demat_investor.demat_account_id
      AND lower(trim(c.name)) = lower(trim(share_demat_investor.name))
    ORDER BY c.id
    LIMIT 1
)
WHERE client_id IS NULL;

COMMIT;

-- Rows below have no matching client. Map each row to the correct client id:
--   UPDATE share_demat_investor SET client_id = <client_id> WHERE id = <row_id>;
-- You can find the client id with:
--   SELECT id, name, pan FROM client ORDER BY name;
SELECT i.id AS investor_row_id,
       i.demat_account_id,
       sda.demat_account_number,
       i.name AS old_investor_name
FROM share_demat_investor i
JOIN share_demat_account sda ON sda.id = i.demat_account_id
WHERE i.client_id IS NULL;
