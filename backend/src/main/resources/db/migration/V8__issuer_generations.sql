ALTER TABLE ca_authorities ADD COLUMN predecessor_id BIGINT NULL;
ALTER TABLE ca_authorities ADD CONSTRAINT fk_ca_predecessor FOREIGN KEY(predecessor_id) REFERENCES ca_authorities(id);
ALTER TABLE ca_authorities ADD COLUMN certificate_sha256 VARCHAR(64) NULL UNIQUE;
ALTER TABLE ca_authorities ADD COLUMN csr_pem TEXT NULL;
ALTER TABLE ca_authorities ADD COLUMN requested_by BIGINT NULL;
ALTER TABLE ca_authorities ADD COLUMN imported_by BIGINT NULL;
ALTER TABLE ca_authorities ADD COLUMN approved_by BIGINT NULL;
ALTER TABLE ca_authorities ADD COLUMN activated_at DATETIME NULL;
ALTER TABLE ca_authorities ADD COLUMN retiring_at DATETIME NULL;
ALTER TABLE ca_authorities ADD COLUMN retired_at DATETIME NULL;
ALTER TABLE ca_authorities ADD COLUMN last_key_check DATETIME NULL;
ALTER TABLE ca_authorities ADD COLUMN active_guard INT GENERATED ALWAYS AS
    (CASE WHEN status='ACTIVE' THEN 1 ELSE NULL END);
CREATE UNIQUE INDEX uq_active_ca ON ca_authorities(active_guard);
CREATE INDEX ix_ca_certificates ON certificates(ca_id,status,not_after);
CREATE TABLE ca_control (
    id INT PRIMARY KEY,
    legacy_id BIGINT NULL,
    request_cutoff BIGINT NOT NULL DEFAULT 0,
    restricted INT NOT NULL DEFAULT 0,
    checkpoint_id VARCHAR(64) NULL,
    backup_time DATETIME NULL,
    restored_at DATETIME NULL
) ENGINE=InnoDB;
INSERT INTO ca_control(id,legacy_id) SELECT 1, MIN(id) FROM ca_authorities WHERE status='ACTIVE';
CREATE TABLE ca_incidents (
    ca_id BIGINT PRIMARY KEY,
    declared_by BIGINT NOT NULL,
    declared_at DATETIME NOT NULL,
    reason VARCHAR(500) NOT NULL,
    FOREIGN KEY(ca_id) REFERENCES ca_authorities(id),
    FOREIGN KEY(declared_by) REFERENCES users(id)
) ENGINE=InnoDB;
