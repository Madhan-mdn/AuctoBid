-- ============================================================================
-- AuctoBid Production Database Setup Script (Option A: Shared Railway MySQL)
-- Purpose: Safely initializes `auctobid_db` and least-privilege `auctobid_user`
--          alongside `winbid_db` WITHOUT modifying or touching `winbid_db`.
-- ============================================================================

-- 0. Pre-flight check: inspect existing databases and check if auctobid_user exists
SHOW DATABASES;
SELECT user, host FROM mysql.user WHERE user = 'auctobid_user';

-- 1. Create the independent AuctoBid database
CREATE DATABASE IF NOT EXISTS auctobid_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

-- 2. Switch exclusively to auctobid_db (do NOT run against winbid_db)
USE auctobid_db;

-- 3. Create the 6 tables matching AuctoBid's JPA entities (ddl-auto=validate)
CREATE TABLE IF NOT EXISTS users (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  full_name VARCHAR(100) NOT NULL,
  email VARCHAR(255) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  role ENUM('buyer','seller','admin') NOT NULL DEFAULT 'buyer',
  phone VARCHAR(20) NULL,
  is_active TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_users_email (email),
  KEY idx_users_role (role)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS auctions (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  seller_id INT UNSIGNED NOT NULL,
  winner_id INT UNSIGNED NULL,
  title VARCHAR(120) NOT NULL,
  description TEXT NOT NULL,
  category VARCHAR(80) NOT NULL,
  item_condition VARCHAR(50) NOT NULL,
  starting_price DECIMAL(12,2) NOT NULL,
  min_bid_increment DECIMAL(12,2) NOT NULL,
  current_highest_bid DECIMAL(12,2) NULL,
  bid_count INT UNSIGNED NOT NULL DEFAULT 0,
  start_time DATETIME NOT NULL,
  end_time DATETIME NOT NULL,
  status ENUM('upcoming','active','completed','cancelled') NOT NULL DEFAULT 'upcoming',
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  KEY idx_auctions_status_end_time (status, end_time),
  KEY idx_auctions_category_status (category, status),
  KEY idx_auctions_seller_id (seller_id),
  KEY idx_auctions_winner_id (winner_id),
  CONSTRAINT fk_auctions_seller FOREIGN KEY (seller_id) REFERENCES users (id) ON DELETE RESTRICT,
  CONSTRAINT fk_auctions_winner FOREIGN KEY (winner_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS auction_images (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  auction_id INT UNSIGNED NOT NULL,
  image_url VARCHAR(500) NOT NULL,
  public_id VARCHAR(255) NOT NULL,
  display_order TINYINT UNSIGNED NOT NULL DEFAULT 0,
  is_primary TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  KEY idx_auction_images_auction_order (auction_id, display_order),
  CONSTRAINT fk_auction_images_auction FOREIGN KEY (auction_id) REFERENCES auctions (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS bids (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  auction_id INT UNSIGNED NOT NULL,
  bidder_id INT UNSIGNED NOT NULL,
  amount DECIMAL(12,2) NOT NULL,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_bids_auction_amount (auction_id, amount DESC),
  KEY idx_bids_auction_created (auction_id, created_at DESC),
  KEY idx_bids_bidder_created (bidder_id, created_at DESC),
  CONSTRAINT fk_bids_auction FOREIGN KEY (auction_id) REFERENCES auctions (id) ON DELETE RESTRICT,
  CONSTRAINT fk_bids_bidder FOREIGN KEY (bidder_id) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS watchlists (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id INT UNSIGNED NOT NULL,
  auction_id INT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_watchlists_user_auction (user_id, auction_id),
  KEY idx_watchlists_auction_id (auction_id),
  CONSTRAINT fk_watchlists_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_watchlists_auction FOREIGN KEY (auction_id) REFERENCES auctions (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS notifications (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id INT UNSIGNED NOT NULL,
  auction_id INT UNSIGNED NULL,
  type ENUM('outbid','auction_won','auction_ended','ending_soon','new_bid','system') NOT NULL,
  message VARCHAR(255) NOT NULL,
  is_read TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  KEY idx_notifications_user_read_created (user_id, is_read, created_at DESC),
  CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_notifications_auction FOREIGN KEY (auction_id) REFERENCES auctions (id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- 4. Create dedicated least-privilege database user for AuctoBid
--    Replace 'REPLACE_WITH_STRONG_PASSWORD' before running.
CREATE USER IF NOT EXISTS 'auctobid_user'@'%' IDENTIFIED BY 'REPLACE_WITH_STRONG_PASSWORD';
GRANT SELECT, INSERT, UPDATE, DELETE ON auctobid_db.* TO 'auctobid_user'@'%';
FLUSH PRIVILEGES;
