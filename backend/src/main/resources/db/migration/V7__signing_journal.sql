-- No FK to the outer transaction. A crash must leave evidence even if it rolls back.
CREATE TABLE signing_journal (
    request_id BIGINT PRIMARY KEY,
    ca_id BIGINT NOT NULL,
    serial_number VARCHAR(64) NOT NULL UNIQUE,
    actor_id BIGINT NOT NULL,
    signed_pem TEXT NULL,
    started_at DATETIME NOT NULL,
    signed_at DATETIME NULL
) ENGINE=InnoDB;

-- Reconcile the committed publication history once when adopting the V5 counter.
INSERT INTO crl_sequences(ca_id,last_crl_number,updated_at)
SELECT c.ca_id,MAX(c.crl_number),CURRENT_TIMESTAMP FROM crl_records c
WHERE NOT EXISTS (SELECT 1 FROM crl_sequences s WHERE s.ca_id=c.ca_id)
GROUP BY c.ca_id;
