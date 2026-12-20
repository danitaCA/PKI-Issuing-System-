# Backup governance

Read the [Phase 6 custody model](../phase-6/backup-and-recovery-architecture.md) and [recovery sequence](../phase-6/disaster-recovery-runbook.md). The following V9 instructions supersede its file layout and credentials. Encryption and database/token separation remain in place. The PKI-2 manifest is for migration V9. A Phase 6 PKI-1 snapshot must be verified with the archived Phase 6 build in an isolated recovery environment before controlled migration. Do not bypass the schema check.

## Authorization and paths

Use a dedicated Windows custodian account. Set PKI_RECOVERY_ROOT to a private, non-linked directory with explicit protected ACLs. Place the isolated closed SoftHSM token directory, a new archive subdirectory and two independent 32-byte key files directly under that root as separately permissioned siblings. Mount key files only for the offline ceremony. Escrow keys independently, never copy the entire root as a backup, and replicate only the encrypted archive set. Use only direct children with simple names. The wrapper rejects inherited or broad permissions, links, traversal and role reuse. The Java command checks canonical parents, distinct keys, non-overwrite, relative token entries and authenticated payloads. The operator must additionally verify ownership, volume encryption, issuer binding and exact token backend before authorizing restore.

Set PKI_RECOVERY_USER and PKI_RECOVERY_PASSWORD separately from the online application and custody identities, plus PKI_MYSQL_BIN, PKI_MYSQL_PORT and the audit variables. Use a least-privilege local MySQL account restricted to the approved schemas. The online service must not receive recovery credentials. Database privileges and filesystem isolation are the authority boundary. Switches record operator attestations and cannot authenticate a person.

## Schedule and validation

Create a Windows scheduled task under the custody identity calling backend/scheduled-backup.ps1 -IntervalHours 1 after a maintenance controller stops writers and token sessions. The task uses PKI_BACKUP_SCHEMA, token, data.key and token.key inside the root. The controller must pass PKI_FENCED_WINDOW_UTC formatted yyyyMMddHH for the current UTC hour only after fencing. Capture the witness to the independent register through a protected channel. The script checks its last completion marker, creates a unique set and records completion only on success. A completion marker is a scheduling aid, never proof of integrity. Do not run against an active token store. There is no autonomous online recovery or automatic deletion service.

~~~powershell
.\backend\recovery.ps1 backup -Schema $source -Vault $vault -Store $store -DataKey $dk -TokenKey $tk -WritersFenced
.\backend\recovery.ps1 verify -Schema $source -Vault $vault -Store $store -DataKey $dk -TokenKey $tk -Checkpoint $witness -WritersFenced -IndependentApproval
~~~

Use the restore and release sequence in the Phase 6 runbook with these V9 paths, schema, credentials, independent witness and latest seal. The original database records creation, verification and failure status, encrypted file checksums and minimum retention. Verify reads both archives, checks authenticated content and compares ciphertext digests. Rechecking an old set does not refresh its creation time. A target starts restricted, records successful offline release in ops_exercise and marks its in-progress snapshot row RESTORED. This records a release checkpoint, not the outcome of all post-release business checks. Record failed and partial drills externally because an unusable target cannot be trusted as the sole evidence store.

## Retention

PKI_RETENTION_DAYS defaults to 35 and permits 35 through 3650. Longer holds must be enforced externally. Configure the monitor backup-hours threshold and schedule against the actual recovery point objective. Require storage-level object lock, independent deletion authorization, evidence preservation and periodic restore tests. Never remove the last verified recoverable copy. The application and wrapper expose no deletion operation and never purge archives. A filesystem administrator can still delete local files. The retention date is policy metadata, not an immutable storage lock.
