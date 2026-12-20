# Phase 7 security verification

## Privilege review

| Capability | Server enforcement and evidence |
| --- | --- |
| Request key and stage public certificates | CA admin without auditor role. Server alias, pinned parent, subject and key checks remain. Required custody guard precedes the ceremony. |
| Activate successor | Separate officer, distinct ids, exact fingerprint and HSM challenge. Live test also races two calls. |
| Compromise | Security officer containment without reactivation. Local declaration cannot replace parent revocation. |
| CRL generation, revocation | Retain method guards and row locking. The original issuer remains responsible. Current DER and OCSP endpoints remain public protocol endpoints. |
| Directory and account administration | CA admin, excluding combined auditor accounts. Session epoch changes on administrative edits and locking. |
| Operational telemetry | Minimal probes public, staff-only detail. Dedicated scrape bearer is scoped to one GET. No unrestricted meter enumeration. |
| Alerts | Admin or officer without auditor role. Acknowledgement leaves the incident active. Only verified condition clearance resolves it. |
| Audit | Staff may inspect and verify. Separate OS and database custody provisions the first and later seals. Signing fails if configured verification fails. |
| Backup and restoration | Offline CLI and managed paths, separate database identity, two independent encryption keys and a current witness. No HTTP shell or deletion endpoint. Approval switches attest to operating procedure. |
| Configuration and secrets | Deployment settings only. Production rejects unsafe role bootstrap, missing custody, dev profiles, insecure CORS and other dangerous settings. No web-based secret editing. |

Privileged operations require authenticated server-side authorization, with explicit independent approval for successor activation. Existing password and JWT flows do not provide a verifiable second factor or a recent MFA assertion. No substitute prompt was added. Restrict privileged sessions using an external identity-aware gateway. Protect against same-origin scripting with secure frontend deployment. Session storage is readable by page scripts. See the [administrative review](monitoring-architecture.md).

## Executed controls

- EnrollmentWorkflowIntegrationTest and its MySQL subclass exercise public liveness, restricted diagnostics, role rejection, JWT logout invalidation, safe metric output and audit-only accounts. Existing refresh replay, lockout, user management and RBAC tests remain in the suite.
- MonitoringTest exercises synthetic sensitive values and newline injection, 500 unrelated requester-like registry tags, lost JDBC availability, scheduled failure and recovery bookkeeping, and unsafe production settings. Health checks use a bounded background worker. An outage during process bootstrap may prevent an HTTP response altogether.
- CheckpointTest checks deleted seals, modified bytes, removal of the latest sequence, rollback of both database and seal against an external minimum, edited history, wrong key and wrong deployment. RolloverRecoveryTest adds an independent local seal with actual MySQL data and verifies blocking and recovery.
- BackupPolicyTest checks sibling escape, relative paths and minimum retention. Live restore rejects tampered archives and inconsistent state. PowerShell parser checks passed for verify-mysql.ps1, recovery.ps1 and scheduled-backup.ps1. A delete operation failed parameter validation. An unapproved restore failed before accessing storage. No positive host ACL provisioning or task registration was performed.
- StatusServiceTest checks issuer binding, unavailable signing, scheduler retry, invalid requests, stale responder behavior and CRL publication. The live exercise checks authorization, deduplication and recovery against actual SoftHSM and MySQL. See [observations](operational-failure-exercise.md).

## Boundaries

Verification is limited to the applications and the controlled environment. No physical HSM failure, production key ceremony, external WORM retention, continuous checkpoint replication, real MFA integration, multi-site failover, crash consistency under power loss or external SLA was proven. A caller controlling both the runtime and custody policy could replace trust inputs. Independent operators must protect those settings. Clock synchronization, storage permissions, collection retention, host logs and external alert coverage are deployment obligations.

The local Compose file and JSON dashboard were validated structurally. Docker Desktop's Linux engine was unavailable. Prometheus scrape delivery and Grafana rendering were not tested against running containers.
