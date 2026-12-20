# Phase 5.1 remediation and verification

20 December 2026 · PKI Issuing CA System

**Controlled-environment result.** The final run passed 127 backend tests and 25 frontend tests with zero failures, errors or skips. The Java 21 package build produced pki-issuing-ca-1.0.0-SNAPSHOT.jar (71,769,089 bytes). All critical and high findings have regression evidence for the tested deployment. Phase 6 was not started.

The final backend total includes 17 MySQL workflow tests, two MySQL migration and persistence tests, five SoftHSM integration tests and one combined live interoperability test. These are subsets of 127. The live interoperability test also uses real MySQL and SoftHSM. The remaining tests include software-provider, H2 and mock-based checks.

### Final Maven output

```text
MySQL 8.0.45 upgraded V4 to V7
[INFO] Tests run: 127, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  02:43 min
```

The native test runner shut down its final loopback server. All five disposable temporary data directories created during the investigation were removed after process checks. Build logs and public verification artifacts remain in backend/target. The test token retains test objects. No existing MySQL application schema was used.

The [independent audit](independent-security-audit.md) records the initial findings. The [interoperability transcript](interoperability-verification.md) contains the public certificate diagnostics and exact OpenSSL commands from the dedicated live run.

## Findings and disposition

| Finding | Change | Evidence and remaining scope |
| --- | --- | --- |
| P51-01 | Required MySQL and SoftHSM checks fail when their prerequisites are absent. The Windows runner creates fresh schemas and generated credentials. | Native MySQL 8.0.45 InnoDB, V1 through V7 on empty schemas and migration from a separate V4 schema. MySqlWorkflowTest inherits the real HTTP controller tests and adds race, rollback, unique key, isolation and deadlock tests. |
| P51-02 | IssuerPolicy validates an independently pinned root, direct PKIX path, validity, issuer identity and CA constraints. Import also requires the pending subject, matching token public key and no other active issuer. | RootCaIsolationSecurityTest covers incorrect pin, another key, a leaf, wrong path length and missing signing usages. No private root key is needed to import. Independently review already active pre-upgrade CA records before activation. |
| P51-03 | A separate transaction reserves a request ID and unique serial before the HSM call. A second independent commit records signed PEM. | SigningJournal, IssuanceCrashRecoveryIntegrationTest and MySqlWorkflowTest. Tests simulate persisted boundary states and outer rollback. No power-failure injection. |
| P51-04 | A scheduler checks the authoritative ledger, takes an issuer row lock, and rechecks publication need. The sequence, signed artifacts and success audits commit together. | MySQL races, rollback, counter discrepancy, stale history, failed signing and delayed retry tests. See the propagation policy below. |
| P51-05 | New leaf certificates can contain AIA OCSP, DER CA Issuers, CRL distribution point, SKI and AKI. The issuer DN and key identifier derive from the actual certificate. | OpenSSL decoded the new extensions. Tests matched the downloaded issuer to the chain. Previously signed certificates are byte-for-byte unchanged. |
| P51-06 | Direct issuer signing, verified responses and authoritative reads with a five-minute window and no response cache. | StatusServiceTest checks issuer name and key separately, unknown serial, SHA-384 rejection, invalid ASN.1, size, multiple requests, nonce rejection, status overlap, stale boundary and unavailable dependencies. |
| P51-07 | Production requires a non-default token PIN, HSM mode, root fingerprint, HTTPS origin, automated CRLs and no test bootstrap or combined dev/test profile. Software-provider keys and H2 databases are isolated by application context. | ProductionSecurityValidatorTest and the complete multi-context regression run. Explicitly activate prod or production. The development profile is unsuitable for public exposure. |
| P51-08 | The adapter associates the public issuer certificate with the non-exportable token key and reopens it by alias. Missing keys no longer cause automatic replacement of CA records. | LiveInteropTest closes Spring and the token session, opens a new application context against the same MySQL schema, compares issuer and CRL bytes and verifies a new signed revoked response. |
| P51-09 | Provider errors returned to clients are generic. Approval and rejection logs omit reviewer comments. Staff-only publication status and audit endpoints use method security. | Authorization and race tests check access and event counts. Database permissions, backups and centralized immutable logging remain operational responsibilities. |

## Operational configuration

Use one active subordinate authority and one trusted external origin. Install Java 21, configure the production datasource and use UTC in Java, MySQL and JDBC. Configure the token library, slot and PIN through deployment secrets. Require an externally provisioned issuer and independently verified public trust anchor. Do not supply a root private key. The isolated live test uses a disposable synthetic hierarchy for test bootstrap. Test keys and the test token must remain separate from deployments.

| Variable | Default | Meaning |
| --- | --- | --- |
| PKI_TRUSTED_ROOT_SHA256 | empty | 64 hex digits of the trusted root DER SHA-256. Verify out of band before import. |
| PKI_PUBLICATION_ORIGIN | empty | Public HTTPS origin without path, query, credentials or trailing slash. Required in production. |
| CA_AUTO_BOOTSTRAP_ENABLED | false | Keep false outside disposable test environments. |
| HSM_ENABLED | true | Required in production. Set SOFTHSM2_LIB, SOFTHSM2_SLOT_INDEX and SOFTHSM2_PIN for the selected provider. |
| CRL_ENABLED | true | Automatic checks. Required in production. |
| CRL_POLL_MS | 15000 | Delay between checks, also initial delay. |
| CRL_LIFETIME_SECONDS | 0 | Zero selects the CA crlValidityHours. Otherwise specify more than the refresh margin. |
| CRL_BACKDATE_SECONDS | 0 | 0 through 300. thisUpdate cannot precede the latest included revocation. |
| CRL_REFRESH_SECONDS | 600 | Reissue when the remaining lifetime reaches this threshold. |
| CRL_MAX_BACKOFF_SECONDS | 60 | Upper limit of exponential retry delay, between 1 and 3600 seconds. |

### Publication and recovery

The healthy-service target is **30 seconds from revocation to an available replacement CRL** with the default 15-second delay and at most 15 seconds combined for scheduler contention, database access, signing, publication and retrieval. The live test uses a one-second delay and asserts a 30-second ceiling. It observed 358 ms in the dedicated run and 837 ms in the first combined run and 621 ms after fixture isolation. These are measurements under test conditions. No fixed upper bound is possible during an outage or a blocked HSM call. Monitor actual latency and alert on a 30-second breach. Previously downloaded artifacts remain in relying parties' possession until their own freshness limits.

The scheduler compares the full revocation count and the latest committed CRL under a CA row lock. Every permanent revocation adds exactly one retained ledger row. Expiration does not remove it. Manual publication through POST /api/v1/crl/generate uses the same lock. A failed transaction preserves the last valid artifact and counter. The public endpoint returns 503 when a newer event exists, the artifact is expired, unavailable, invalid or inconsistent, or the counter has rolled back. A still-valid prior artifact with unchanged status remains usable. Restore service and inspect GET /api/v1/crl/status and /api/v1/crl/history as an officer, auditor or admin. Failure count and retry time are process-local. Each node rechecks durable state after restart. Backoff starts at two seconds and is sampled at the next poll. Database outages can also prevent writing failure audit events. Retain external logs and reconcile against publication history. Never manually decrement a counter or restore an old snapshot without comparing the last externally published number.

A deadlock victim rolls back. The HTTP layer translates pessimistic locking failures to conflict. Check authoritative status before resubmitting. Automatic publication retries failed jobs. In MySQL tests, concurrent requests produced one revocation event and one matching audit event, one pending renewal and two distinct sequential manual CRL numbers. A forced deadlock committed one transaction and rolled back the other.

### Signing reconciliation

V7 deliberately avoids an outer transaction foreign key in the journal. Never purge or reset its request IDs or serials. Disable automated retries for a journal row with no signed artifact. It represents either an interrupted reservation or a possible signature whose output never reached the database. Quarantine that serial and reconcile HSM and application audit records. A verified saved PEM can be reconciled with the original request, issuer, key and serial. No automatic second signature is attempted. Escalate unresolved cases to the CA security officer. A request with a durable signed artifact can retry the existing issuance route after authorization and policy revalidation. Never expose signing material in the journal. Provision spare pool capacity for the independent transaction while the caller holds a connection.

### Protocol policy

The controlled environment uses binary POST at /api/v1/ocsp with application/ocsp-request. GET is optional for this uncached deployment under [RFC 6960 Appendix A](https://www.rfc-editor.org/rfc/rfc6960#appendix-A). Only unsigned single-CertID requests without extensions are accepted. Use -no_nonce. Unsupported request forms return malformedRequest. The responder uses SHA-1 or SHA-256 for the issuer identifiers, separate from the issuer signature algorithm. It returns unauthorized for a different issuer, signed UNKNOWN for an unissued serial under the correct issuer, and tryLater on service failure. A certificate already expired can still have GOOD revocation status. Validate the complete trust path and dates separately. Enforce MIME types, TLS, traffic limits and no-store at the edge. No delegated OCSP key is provisioned.

Expose /api/v1/ca/issuer.der, /api/v1/ocsp and /api/v1/crl/current at the configured origin. Check origin routing from the relying network before issuance. For legacy leaves without AIA or CDP, configure relying clients explicitly until replacement. See [RFC 5280](https://www.rfc-editor.org/rfc/rfc5280) for certificate and CRL processing.

## Verification history

The baseline used Java 21 and the same on-host SoftHSM library. The MySQL server installed under Program Files was separate from the shell PATH. No existing service or production schema was changed. The first isolated runner used an incompatible root host identity for shutdown. That specific disposable process was stopped and the runner now creates a dedicated loopback control account. Initialization creates its new empty directory offline. The startup SQL assigns generated credentials before serving connections.

| Command or run | Passed | Failed | Skipped | Errors |
| --- | ---: | ---: | ---: | ---: |
| Backend baseline | 101 | 0 | 1 | 0 |
| Frontend baseline | 25 | 0 | 0 | 0 |
| Focused MySQL workflow, migrations, trust, recovery and status | 28 | 0 | 0 | 0 |
| Dedicated live interoperability | 1 | 0 | 0 | 0 |
| First combined backend run | 121 | 0 | 0 | 6 |
| Final backend package and regression | 127 | 0 | 0 | 0 |
| Frontend regression | 25 | 0 | 0 | 0 |

The first combined run detected cross-context key substitution from the test provider's static map. The certificate builder correctly refused the mismatched key. Each test provider now owns its own key map and each H2 application context receives a unique schema URL. The real MySQL and live token tests use separate schemas. No assertion was relaxed.

PowerShell commands from the repository root

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot'
Set-Location backend
mvn.cmd '-Djacoco.skip=true' test -l target/audit-baseline.log
Set-Location ..
& .\backend\verify-mysql.ps1 -Tests 'MySqlMigrationAndPersistenceIntegrationTest,MySqlWorkflowTest,StatusServiceTest,RootCaIsolationSecurityTest,IssuanceCrashRecoveryIntegrationTest,ProductionSecurityValidatorTest'
& .\backend\verify-mysql.ps1 -Port 33952 -Tests LiveInteropTest
& .\backend\verify-mysql.ps1
Set-Location frontend
npm.cmd run test:unit
.\node_modules\.bin\vue-tsc.cmd --noEmit
npm.cmd run build
```

The verification runner calls mvn.cmd -Djacoco.skip=true -Dtest=*Test package -l target/mysql-verification.log. The log is replaced per invocation. Coverage instrumentation is disabled. Frontend typecheck exited cleanly and Vite transformed 135 modules in the production build. The runner requires an unused port, native MySQL Server binaries, an isolated test token and OpenSSL. It does not install software or reconfigure system services. Retire disposable token objects according to test-token policy. These results do not establish FIPS status, production HSM readiness, a disaster recovery guarantee or a production network service level.
