# Backup readiness · Phase 9.1

Phase 9 recorded zero backup rows and no verified timestamp in the disposable deployment. BACKUP_OVERDUE was expected. The separate earlier recovery exercise recorded 68,862 ms through restart and reconciliation. This is historical evidence only.

The monitoring path queries the latest start time among VERIFIED rows whose verified_at falls between start and the evaluation time. A missing result or age beyond the configured window raises BACKUP_OVERDUE. Integrity and failure alerts remain independent.

RolloverRecoveryTest uses the live source schema, RecoveryVault and a separate restore schema. It checks the overdue predicate before backup, reads the real verified_at after verification, then evaluates the same query at verified_at plus 25 hours against a 24-hour threshold. This checks elapsed-time behavior without changing database records or the system clock. The first run stopped at CSR creation.

A predicate check alone cannot verify the deployed scheduler, alerts or dashboard. Require matching alert transitions, restore checks for certificates, revocations, CRLs, signing journal and audit seals and a fresh timestamp in the target environment. Require separate backup key custodians, locked offsite storage, retention evidence and witnessed restores before operational use. No manual metadata or alert suppression.

## December 30 full retry

RolloverRecoveryTest passed in 87.22 seconds. The source VERIFIED row reported 2026-12-30T12:18:13 UTC, age one second and overdue=false. The missing-backup and simulated later-time assertions both passed. Wrong key, modified ciphertext and incorrect recovery anchor checks remained in force. Restoring to the isolated schema through restart and release checks took 23,621 ms (recovery-time.txt). The token returned to ready and the outage alert resolved. This evidence covers the test schema and predicate. It does not clear a warning in any other database.
