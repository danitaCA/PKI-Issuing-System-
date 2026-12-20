ALTER TABLE users ADD COLUMN session_epoch BIGINT NOT NULL DEFAULT 0;
CREATE TABLE ops_alert (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 source VARCHAR(64) NOT NULL,
 severity VARCHAR(16) NOT NULL,
 state VARCHAR(16) NOT NULL,
 opened_at DATETIME(6) NOT NULL,
 observed_at DATETIME(6) NOT NULL,
 acknowledged_at DATETIME(6),
 acknowledged_by BIGINT,
 resolved_at DATETIME(6),
 active_source VARCHAR(64) GENERATED ALWAYS AS (CASE WHEN state='RESOLVED' THEN NULL ELSE source END),
 UNIQUE (active_source),
 FOREIGN KEY (acknowledged_by) REFERENCES users(id)
) ENGINE=InnoDB;
CREATE INDEX ix_alert_state ON ops_alert(state,observed_at);
CREATE TABLE ops_backup (
 id VARCHAR(64) PRIMARY KEY,
 started_at DATETIME NOT NULL,
 verified_at DATETIME,
 retain_until DATETIME NOT NULL,
 result VARCHAR(16) NOT NULL,
 data_digest VARCHAR(64),
 token_digest VARCHAR(64)
) ENGINE=InnoDB;
CREATE TABLE ops_exercise (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 snapshot_id VARCHAR(64) NOT NULL,
 completed_at DATETIME NOT NULL,
 outcome VARCHAR(16) NOT NULL,
 operator_id VARCHAR(100) NOT NULL
) ENGINE=InnoDB;
CREATE TABLE ops_job (
 name VARCHAR(32) PRIMARY KEY,
 last_run DATETIME(6),
 last_success DATETIME(6),
 failures INT NOT NULL DEFAULT 0
) ENGINE=InnoDB;
INSERT INTO ops_job(name) VALUES ('publication'),('expiration'),('monitor');
CREATE TABLE ops_custody (
 id INT PRIMARY KEY,
 required_seq BIGINT NOT NULL,
 sealed_position BIGINT NOT NULL
) ENGINE=InnoDB;
INSERT INTO ops_custody VALUES(1,0,0);
