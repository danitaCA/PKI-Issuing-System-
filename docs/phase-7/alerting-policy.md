# Operational alert policy

Operations collects staff-safe state every 30 seconds by default. A new condition opens one database record with code, severity and UTC observation timestamps. The V9 unique generated active_source index prevents multiple open records for a source. Each sample refreshes observed_at. The UI suppresses duplicate notifications by showing this single record. Alerts aggregate across issuer generations. Inspect the per-issuer table for the affected key or CRL.

An authorized CA administrator or security officer can acknowledge a specific OPEN id once. An auditor cannot acknowledge even if also assigned another role. The authenticated user id and UTC time are recorded. Acknowledgment never clears a failed condition. A positive recovery observation after the cooldown resolves the incident. A later recurrence opens a new record. Transitions also create security audit events. Source detail and acknowledgement history stay in MySQL. Query the audit store under authorized investigation for more than the 100 latest displayed records. No third-party messages are sent.

| Source | Detection and disposition |
| --- | --- |
| HSM_UNAVAILABLE, HSM_AUTH_FAILED, HSM_OPERATION, KEY_UNAVAILABLE | Provider unavailable, failed authentication, recent failed probe or signature, or inaccessible/mismatched serving key. Check external startup logs if authentication failed before scheduling began. |
| CA_UNAVAILABLE, CA_EXPIRY, KEY_RETIREMENT | Ineligible active issuer or warning horizon reached. |
| ISSUANCE_FAILURES | Three failed service calls inside the five-minute signal window. Check outcomes before attributing to infrastructure. |
| CRL_EXPIRING, CRL_STALE, CRL_PUBLICATION | Short validity, expired, absent or unverifiable publication, or failed publication attempt. |
| OCSP_FAILURE, REVOCATION_LAG | Local signer ineligible, recent responder fault or outstanding propagation over 60 seconds. |
| JOURNAL_BACKLOG | A reserved or signed journal entry has no materialized certificate or signed payload. Check for in-flight transactions before intervening. |
| DATABASE_UNAVAILABLE, SAMPLER_FAILED, JOB_FAILED | Dependency or sampling failure, stale job heartbeat or failed job. The process retains a database outage indication until persistence is possible. |
| BACKUP_OVERDUE, BACKUP_INTEGRITY, BACKUP_FAILED | No timely verified snapshot, invalid authentication or checksum, failed or abandoned creation. Preserve evidence. |
| ADMIN_DENIED | Observed forbidden or unauthenticated request to a monitored admin route. Assess caller context from authorized records. |
| AUDIT_INTEGRITY, RECOVERY_INCONSISTENT | Required evidence missing, invalid, older than policy, or restricted recovery state. Halt signing. A restricted startup may be rejected before alerting runs. |

ADMIN_DENIED, CA_EXPIRY, KEY_RETIREMENT, CRL_EXPIRING and BACKUP_OVERDUE are warnings. Other conditions are critical. Repeated administrative denials or any corroborated compromise warrant immediate escalation. The default suppression period after the last failing sample is 30 seconds. Set app.ops.cooldown-seconds to adjust it. Never suppress a real failure by manually editing alert rows.

Settings under app.ops include failure-window-seconds (300), issuance-failures (3), crl-warning-seconds (600), propagation-seconds (60), backup-hours (24), job-stale-seconds (180), period-ms (30000) and stale-seconds (90). Adjust backup-hours to the deployment RPO. The warning window app.ca.warning-days defaults to 90. Windowed fault signals live in the current process. Persisted alerts survive restarts. A process failure during a database outage can lose observations. Use independent process, availability, database and log monitoring. Acknowledgements and monitoring errors never grant issuance rights.
