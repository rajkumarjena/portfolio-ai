-- SHARE_V4 #3/#4: one-time data fix for Smallcase Setup investors.
-- Investor names change from free text to a client id (you or a family member).
--
-- WHEN TO RUN
--   Run this script ONE time, BEFORE deploying the new code.
--   Skip it on a fresh database (the new code creates client_id itself).
--
-- HOW TO RUN (SQLite)
--   1. Stop the application.
--   2. Make a safe copy of portfolio.db.
--   3. Run:
--        sqlite3 "$HOME/portfolio.db" < smallcase-configuraiton_fix.sql
--   4. Read the SELECT output at the end. It shows any investor row that could
--      not be matched to a client name. Fix those rows with the UPDATE example
--      below, then check again.
--   5. Start the new code. Hibernate now finds client_id and keeps it.
--
-- NOTES
--   * The old name column is kept for audit. The new code does not read or
--     write it. After you verify the data you can remove it with:
--         ALTER TABLE smallcase_investor DROP COLUMN name;
--   * The match uses the smallcase owner and their family members only, with a
--     trimmed, case-insensitive name compare.
--   * Rows used by smallcase_transaction must not be deleted. Fix their
--     client_id instead, so past transactions keep their investor.
--   * This script is for this deployment only. Do not run it a second time.

BEGIN TRANSACTION;

ALTER TABLE smallcase_investor ADD COLUMN client_id INTEGER;

UPDATE smallcase_investor
SET client_id = (
    SELECT c.id
    FROM smallcase sc
    JOIN client c ON (
        c.id = sc.client_id
        OR EXISTS (
            SELECT 1
            FROM client_family_member fm
            WHERE fm.client_id = sc.client_id
              AND fm.member_client_id = c.id
        )
    )
    WHERE sc.id = smallcase_investor.smallcase_id
      AND lower(trim(c.name)) = lower(trim(smallcase_investor.name))
    ORDER BY c.id
    LIMIT 1
)
WHERE client_id IS NULL;

COMMIT;

-- Rows below have no matching client. Map each row to the correct client id:
--   UPDATE smallcase_investor SET client_id = <client_id> WHERE id = <row_id>;
-- You can find the client id with:
--   SELECT id, name, pan FROM client ORDER BY name;
SELECT i.id AS investor_row_id,
       i.smallcase_id,
       sc.name AS smallcase_name,
       i.name AS old_investor_name
FROM smallcase_investor i
JOIN smallcase sc ON sc.id = i.smallcase_id
WHERE i.client_id IS NULL;
