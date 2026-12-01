-- The schema as Hibernate's ddl-auto created it before Flyway was introduced.
-- Existing databases are baselined at version 1 and skip this script.

CREATE TABLE IF NOT EXISTS users (
    id       BIGINT NOT NULL AUTO_INCREMENT,
    email    VARCHAR(255),
    password VARCHAR(255),
    role     VARCHAR(255),
    username VARCHAR(255),
    PRIMARY KEY (id)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS url_mapping (
    id           BIGINT NOT NULL AUTO_INCREMENT,
    click_count  INT    NOT NULL,
    created_date DATETIME(6),
    original_url VARCHAR(255),
    short_url    VARCHAR(255),
    user_id      BIGINT,
    PRIMARY KEY (id),
    CONSTRAINT fk_url_mapping_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS click_event (
    id             BIGINT NOT NULL AUTO_INCREMENT,
    click_date     DATETIME(6),
    url_mapping_id BIGINT,
    PRIMARY KEY (id),
    CONSTRAINT fk_click_event_url_mapping FOREIGN KEY (url_mapping_id) REFERENCES url_mapping (id)
) ENGINE = InnoDB;
