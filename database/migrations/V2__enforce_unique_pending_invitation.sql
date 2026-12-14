-- Migration V2: Enforce at most one PENDING team invitation per (project_id, recipient_id)
-- Target DBMS: MySQL 8.4+ (InnoDB)
-- Status: PREPARED ONLY — NOT executed against skillbridge or skillbridge_qa.
--
-- Prerequisites (read-only verification before executing in any environment):
--   1. Confirm zero duplicate PENDING pairs exist:
--        SELECT project_id, recipient_id, COUNT(*) AS pending_count
--        FROM team_invitations
--        WHERE status = 'PENDING'
--        GROUP BY project_id, recipient_id
--        HAVING COUNT(*) > 1;
--   2. Take a verified logical dump (mysqldump --single-transaction) before applying DDL.
--   3. If duplicates exist in a future environment, remediate them first by keeping the
--      earliest (or latest) PENDING row and marking older duplicates CANCELLED before
--      applying the ALTER TABLE statement below.
--
-- Design notes:
--   - Uses deterministic VIRTUAL generated columns so historical ACCEPTED, REJECTED,
--     and CANCELLED invitations evaluate to NULL in both generated columns.
--   - In MySQL 8.4 InnoDB B-tree UNIQUE indexes, NULL tuples are treated as distinct,
--     so unlimited historical invitations (and re-invitation after decline/cancel)
--     remain allowed while concurrent duplicate PENDING inserts trigger SQL error 1062
--     (SQLState 23000), translated by JdbcInvitationDao into ValidationException (HTTP 400).
--   - Interacts safely with existing row-level locking in JdbcInvitationDao.create():
--     application locks projects -> project_members -> team_invitations (FOR UPDATE)
--     while uq_pending_invitation acts as an authoritative database safety net.

ALTER TABLE team_invitations
    ADD COLUMN pending_project_id BIGINT
        GENERATED ALWAYS AS (CASE WHEN status = 'PENDING' THEN project_id ELSE NULL END) VIRTUAL,
    ADD COLUMN pending_recipient_id BIGINT
        GENERATED ALWAYS AS (CASE WHEN status = 'PENDING' THEN recipient_id ELSE NULL END) VIRTUAL,
    ADD CONSTRAINT uq_pending_invitation UNIQUE (pending_project_id, pending_recipient_id);

-- =============================================================================
-- Rollback / Recovery Script (execute only if reverting Migration V2)
-- =============================================================================
-- ALTER TABLE team_invitations
--     DROP INDEX uq_pending_invitation,
--     DROP COLUMN pending_recipient_id,
--     DROP COLUMN pending_project_id;
