CREATE UNIQUE INDEX uq_predecessor ON certificates(renewed_from_serial);
CREATE UNIQUE INDEX uq_successor ON certificates(renewed_to_serial);
CREATE INDEX ix_renewal_state ON enrollment_requests(renewed_certificate_serial,status);
CREATE INDEX ix_expiration ON certificates(status,not_after);
CREATE UNIQUE INDEX uq_revoked_certificate ON revocation_records(certificate_id);
ALTER TABLE crl_records MODIFY COLUMN crl_pem LONGTEXT NOT NULL;
