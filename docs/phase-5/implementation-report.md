# Phase 5 implementation report

> Phase 5.1 supersedes the operational instructions and limitations below. See the [audit](independent-security-audit.md), [remediation report](phase-5.1-remediation-report.md) and [interoperability evidence](interoperability-verification.md). The original results below remain the baseline. Real MySQL, automatic publication, configured discovery extensions, the signing journal and live restart verification were added in Phase 5.1.

20 December 2026 · Controlled test deployment

## Changes

The Spring Boot application uses the existing V5 entities and tables. V6 adds unique renewal and revocation indexes, indexes for expiration and renewal state, and LONGTEXT capacity for the PEM copy of a full CRL. The Phase 1 architecture lives in docs/phase-1. Phase 3 and Phase 4 reports describe the existing enrollment and issuance boundaries. The initial Phase 5 plan is preserved with a superseding revision.

See the [README](../../README.md#phase-5-controlled-deployment) for configuration, roles, commands and recovery. No changes to Phase 6 or root provisioning.

* LifecycleController locks the certificate before mutation. A successful revocation writes the authenticated actor, justification, peer address, UTC time and standardized reason in the transaction that updates the certificate and inserts the audit event. Replays return the original result. Owners contact authorized staff outside the application. Auditors cannot mutate lifecycle state, including in mixed roles. Hold and unhold remain unavailable. An existing SUSPENDED record produces a responder error unless there is an authoritative revocation record.
* Renewal checks ownership, certificate signature and identity, unchanged profile, subject and ordered SANs, a different key and normal enrollment policy. The original enrollment request is the identity reference. GET /api/v1/enrollment/requests/{id} reports approval status. Approval and issuance retain existing controls. Issuance and signed-attempt recovery share predecessor linkage. A rejected or cancelled renewal can be resubmitted. New keys are checked against previously issued fingerprints. This is not a global key reservation across unrelated in-flight requests.
* ExpirationService uses a UTC Clock and locked batches. The scheduler does not change REVOKED records. An overdue ACTIVE record can remain visible until processed. The operation checks actual time before accepting a renewal or revocation.
* StatusService uses one active issuing authority. It verifies the signer certificate lifetime, key usage and signature. CRLs include AKI, issuer, number, UTC dates and every persisted revocation, including those past certificate expiry. Reason zero uses the default unspecified semantics. A signed artifact, publication audit and number commit together. No file publication step exists. Reconciliation compares entry count to the append-only issuer ledger. A failed publication cannot replace a committed artifact. The next successful publication may reuse an unpublished rolled-back number.
* OCSP uses one indexed authoritative read per serial with no cache. An expired issued certificate with a verified issuer and no revocation can return GOOD for revocation status only. Clients must separately validate time and trust. The issuer certificate signs directly. Only binary POST is supported. Request extensions including nonces are rejected. The status endpoint probes key availability without a signing operation. The public CRL route returns only the current verified DER. The latest 100 history entries are available to staff. Historical DER and PEM remain in the database.
* Vue fetches full details on inspection, offers owners a new CSR form, and requires staff confirmation before revocation. Staff can inspect publication history and trigger publication. The backend owns all permissions.

## Verification

Commands ran in backend or frontend as appropriate. Maven logs are under backend/target and are local build outputs. Windows required elevated execution for Vitest child processes and token access.

| Command | Result |
| --- | --- |
| mvn.cmd test | Baseline 92 total, 90 passed, one live CKR_GENERAL_ERROR, one skipped MySQL check |
| npm.cmd run test:unit | Baseline sandbox spawn EPERM, elevated retry 23 passed |
| mvn.cmd -Dtest=ExpirationTest,FlywayMigrationAndSchemaTest test | 4 passed |
| mvn.cmd -Dtest=LifecycleTest,CaIssuanceServiceTest test | 8 passed |
| mvn.cmd -Dtest=StatusServiceTest test | CRL 1 passed, then CRL and OCSP 2 passed |
| mvn.cmd -Dtest=SoftHsmPkcs11IntegrationTest test | Elevated standalone retry succeeded with JDK instrumentation warnings. Superseded by Java 21 runs |
| mvn.cmd test -l target/full5.log | Java 21, 99 total, 98 passed and one skipped. JaCoCo reported class mismatches. No coverage claim |
| mvn.cmd -Dtest=EnrollmentWorkflowIntegrationTest#lifecycleRoundTrip -Djacoco.skip=true test -l target/round.log | 1 passed with H2 and software test keys |
| mvn.cmd -Djacoco.skip=true test -l target/phase5-final.log | 101 total, 100 passed, one skipped. Live SoftHSM CRL and OCSP signatures verified |
| npm.cmd run test:unit | 5 files, 25 passed |
| .\node_modules\.bin\vue-tsc.cmd --noEmit | No diagnostics |
| npm.cmd run build | 135 modules transformed, built in 48.28s |

Final regression command in PowerShell

```powershell
undefined
```

The SoftHSM class includes live generation, denied extraction, token signing, signature verification and negative configuration cases. The protocol fixture uses H2 and test issuer metadata. The live branch uses the same non-exportable token key for CRL and OCSP. Software-provider tests separately cover GOOD, REVOKED, UNKNOWN, issuer mismatch, unsupported algorithm, malformed DER, signing failure, CRL freshness, concurrent numbering and rollback on audit insert failure. No FIPS or production HSM certification is implied.

## Deployment checks still required

* The MySQL test assumes localhost:3306/pki_test_disposable_db is available. Provision an isolated disposable instance matching the existing test configuration, then run mvn.cmd -Dtest=MySqlMigrationAndPersistenceIntegrationTest test there. Confirm V6 and repeat concurrency tests against the deployment engine. H2 cannot establish MySQL lock behavior.
* Protect the audit and revocation tables with database grants, immutable backups and external monitoring. The V5 hash columns remain unused. There is no cryptographically chained audit log. No HSM secret or private key is stored. Restrict access to original justifications.
* Set operational alerts for approaching CRL expiry, failed publication, scheduler backlog and token availability. Publication is manual. Confirm external TLS, rate limiting, trusted issuer provisioning, client clock synchronization and hard-fail behavior. No external URL configuration or automatic distribution point insertion was added.
* Test issuer rollover separately before changing the active subordinate. The current service does not publish for multiple simultaneous issuers. The application trusts the existing CA import/provisioning process. Validate the offline root chain independently.

The final workflow suite includes independent transactions racing to revoke one issued test leaf with different reasons. Both calls returned the same timestamp and reason, with one persisted event and one audit record. The enrollment round trip also exercised owner isolation, RA review, renewal linkage and a full CRL publication.

Final Maven result. [WARNING] Tests run: 102, Failures: 0, Errors: 0, Skipped: 1 BUILD SUCCESS in 06:47. JaCoCo disabled for this run. Earlier runs emitted Surefire shutdown warnings.
