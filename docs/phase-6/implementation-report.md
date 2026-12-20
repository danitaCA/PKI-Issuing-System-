# Phase 6 implementation and verification

20 December 2026 · Windows development environment · Java 21 · Spring Boot 3.3.4 · MySQL 8.0 · SoftHSM 2

## What changed

- [Inspection and baseline](implementation-plan.md) identified single-issuer dependencies before changes. Flyway V8 adds a nullable predecessor link, actor and timestamp metadata, an enforced active-generation limit, a control row and an incident table. V1 through V7 remain intact. The upgrade exercise runs through V7 before V8. For older authorities, the inventory derives absent certificate fingerprints from stored PEM. Historical approval timestamps remain unknown.
- [Lifecycle](ca-lifecycle-state-machine.md) and [ceremony](ca-rollover-ceremony.md) separate HSM initialization, offline signing, certificate validation and independent activation. Import cannot directly activate an issuer. New keys use random aliases. The default allowlist applies to new ceremonies and retains interoperability with older issuers.
- Issuance locks and revalidates the chosen authority. A dedicated global serial constraint keeps serial-only lookup compatible. Certificate paths, journal identity, CRL numbering, legacy discovery and OCSP signer selection remain issuer-specific. Scheduled renewal also considers retiring authorities.
- [Compromise response](ca-compromise-response.md) records the incident and blocks release of old requests after replacement. No API exposes a private key, destroys an old signing handle or automatically revokes a subordinate at the parent.
- The CA enclave provides role-aware ceremony actions, public CSR download, fingerprint confirmation, issuer hierarchy, incident information, CRL freshness, local OCSP eligibility and backup and restore timestamps. The timestamps do not attest to archival custody or disaster readiness.
- The [offline utility](backup-and-recovery-architecture.md) and [runbook](disaster-recovery-runbook.md) separate database and token encryption. The restored application refuses to start before offline verification. Recovery requires current state evidence, access to isolated keys and an independently authenticated trust anchor.

## Verification

~~~powershell
.\backend\verify-mysql.ps1
cd backend
mvn.cmd '-Djacoco.skip=true' '-Dtest=AuthorityEligibilityTest' test -l target/eligibility.log
cd ..\frontend
npm.cmd run test:unit
.\node_modules\.bin\vue-tsc.cmd --noEmit
npm.cmd run build
cd ..
git diff --check
~~~

| Execution | Passed | Failed | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| Baseline backend package | 127 | 0 | 0 | 0 |
| Baseline frontend | 25 | 0 | 0 | 0 |
| Phase 6 backend package | 128 | 0 | 0 | 0 |
| Additional AuthorityEligibilityTest | 5 | 0 | 0 | 0 |
| Phase 6 frontend | 27 | 0 | 0 | 0 |

The backend package completed in 8 minutes 14 seconds. It included 17 MySqlWorkflowTest cases, two MySqlMigrationAndPersistenceIntegrationTest cases, five SoftHsmPkcs11IntegrationTest cases, one LiveInteropTest and one RolloverRecoveryTest. These are part of 128, not additional executions. Five distinct guard tests were added after Maven compiled that suite and ran separately, giving **133 distinct backend tests passed**. Earlier focused runs are excluded. The original 127-test baseline is separate.

The full rollover test took 229 seconds including schema creation, isolation, key generation and ceremonies. Within it, the timed recovery segment took 35.377 seconds, including negative validation and post-recovery checks. The Java recovery entry point performed the positive drill. PowerShell syntax and refusal without independent approval were checked separately, and the packaged entry point rejected empty arguments. Positive Windows ACL provisioning through the wrapper was not exercised. Temporary MySQL directories from completed verification runs were removed after shutdown.

Vue type checking and the production build passed with 138 transformed modules. Git whitespace checks included tracked and new files. Local evidence is in backend/target/mysql-verification.log, eligibility.log, ceremony-roll.log, ceremony-resume.log, ceremony-restart.log, recovery-time.txt and interop/verification.txt. These generated logs are excluded from the repository.

[Cryptographic transcript](interoperability-verification.md) · [Security findings and boundaries](security-verification-report.md)

## Operational boundaries

The development drill uses clean process stops and a disposable, closed SoftHSM directory. The offline test root signs public CSRs in a separate JVM from the issuing service. The target uses a new database, a new token path and new issuer-service processes. The live test harness uses local HTTP under loopback isolation. Advertised client URLs require operator-managed HTTPS outside this harness.

The initial recovery runs stopped on a MySQL collation mismatch and then on non-identical SQL dump serialization. Reconciliation now compares PEM and serial bytes explicitly. The current witness hashes column metadata and ordered row contents across all application and migration tables. Authenticated payloads retain their separate checksums. Restoration does not rely on comparing SQL output text.

Operational approval, release eligibility since the last backup, escrow, retention enforcement, independently audited configuration, realistic failover, vendor hardware recovery and long-term service commitments remain deployment responsibilities. No production availability, hardware assurance or compliance guarantee follows from these tests. Phase 7 was outside scope.
