# Internal verification only

Release is held. This runbook describes isolated engineering verification. No real identities, organizational trust, public-facing service or trust-store installation.

1. Use a disposable Windows account, JDK 21, Maven, compatible Node 24.15+, Git OpenSSL, local MySQL binaries, Docker Desktop Linux amd64 and the disposable SoftHSM setup in [README](../../README.md). Verify the test token directory, slot isolation and unused ports. Never initialize or overwrite an existing token.
2. Follow [installation and teardown](../phase-8/deployment-runbook.md). Build from the checkpoint, run tests, fetch pinned packages, create a fresh private lab directory and use a unique Compose project name. Check both configurations and use only the lab overlay for startup. Abort if a signature or checksum fails.
3. Confirm health of database, app, proxy, Prometheus and Grafana. Run deploy/exercise.mjs for synthetic enrollment and publication. Verify signed GOOD and REVOKED with OpenSSL, then CRL membership. Check deploy/exercise.mjs --health and deploy/dashboard.mjs --render with the runbook prerequisites.
4. For BACKUP_OVERDUE check the latest qualifying VERIFIED timestamp and UTC policy. Record an empty test schema as missing evidence. Do not manufacture rows, change the clock, lower thresholds or silence the alert. For a persistent environment stop promotion and follow [backup governance](../phase-7/backup-governance.md). Require independent restore evidence.
5. Stop on failed issuer binding, custody failure or inconsistent recovery. Preserve only sanitized evidence. Shut down the exact project with its two Compose files and remove its disposable volumes. Verify no test process holds the named directories before deleting the generated lab and database directories. Keep secrets and logs out of version control.

## Phase 9.1 engineering rehearsal only

Use disposable trust and synthetic identities. After issuance open /validation and submit the issued PEM with its DNS SAN. Expect GOOD and VALID. Revoke that serial and repeat with the same certificate. Require REVOKED and INVALID. Stop on indeterminate status. Keep BACKUP_OVERDUE visible until verification in this database. Preserve sanitized evidence and destroy the disposable lab. Distribution remains on hold.
