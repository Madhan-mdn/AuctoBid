-- ============================================================================
-- AuctoBid Database Verification Script (Read-Only)
-- Purpose: Confirms auctobid_db tables, auctobid_user isolation, and that
--          winbid_db remains completely intact.
-- ============================================================================

-- 1. Confirm both databases exist independently
SHOW DATABASES;

-- 2. Confirm all 6 tables exist in auctobid_db
USE auctobid_db;
SHOW TABLES;

-- 3. Confirm auctobid_user ONLY has DML grants on auctobid_db.* (zero access to winbid_db)
SHOW GRANTS FOR 'auctobid_user'@'%';

-- 4. Confirm auctobid_db starts clean (0 rows)
SELECT
  (SELECT COUNT(*) FROM auctobid_db.users) AS auctobid_users,
  (SELECT COUNT(*) FROM auctobid_db.auctions) AS auctobid_auctions;

-- 5. Read-only sanity check that winbid_db records are untouched
SELECT
  (SELECT COUNT(*) FROM winbid_db.users) AS winbid_users,
  (SELECT COUNT(*) FROM winbid_db.auctions) AS winbid_auctions;
