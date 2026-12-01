-- Required fields, unique usernames and emails.
ALTER TABLE users
    MODIFY username VARCHAR(50)  NOT NULL,
    MODIFY email    VARCHAR(255) NOT NULL,
    MODIFY password VARCHAR(100) NOT NULL,
    MODIFY role     VARCHAR(30)  NOT NULL,
    ADD CONSTRAINT uk_users_username UNIQUE (username),
    ADD CONSTRAINT uk_users_email UNIQUE (email);

-- Short codes are unique and case-sensitive (binary collation), so "abc" and
-- "ABC" are different links. Long URLs fit in 2048 characters.
-- The unique index is what makes redirect lookups fast.
-- user_id and url_mapping_id stay nullable in SQL: MySQL can't change a column
-- used by a foreign key, and the entities already require them.
ALTER TABLE url_mapping
    MODIFY original_url VARCHAR(2048) NOT NULL,
    MODIFY short_url    VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    MODIFY click_count  BIGINT NOT NULL DEFAULT 0,
    MODIFY created_date DATETIME(6) NOT NULL,
    ADD COLUMN expires_at DATETIME(6) NULL,
    ADD CONSTRAINT uk_url_mapping_short_url UNIQUE (short_url),
    ADD INDEX idx_url_mapping_user_created (user_id, created_date);

-- Analytics read clicks by link and date range.
ALTER TABLE click_event
    MODIFY click_date DATETIME(6) NOT NULL,
    ADD INDEX idx_click_event_url_date (url_mapping_id, click_date);
