# Independent Phase 5 audit

20 December 2026. Scope includes the uncommitted Phase 5 files, V1–V6, the security and CA configuration, service and web code, test fixtures, Vue components and the implementation plan and report. Findings describe the pre-remediation snapshot. See the remediation report for disposition.

## Baseline

Java 21 mvn.cmd -Djacoco.skip=true test -l target/audit-baseline.log reported 102 total, 101 passed, zero failures or errors and one skip. The five SoftHsmPkcs11IntegrationTest methods are included. Only the positive token branch exercises the live signing path. MySqlMigrationAndPersistenceIntegrationTest.testFlywayAndPersistenceOnRealMySql skipped after its hardcoded localhost:3306/pki_test_disposable_db login failed. Dynamic properties otherwise leave the test H2 configuration intact. npm.cmd run test:unit passed 25 in five files.

| ID | Severity | Evidence and affected component | Required control and regression |
| --- | --- | --- | --- |
| P51-01 | High | MySQL test catches every connection exception and assumes availability. SoftHSM assumes library presence. V6 changes uniqueness and CRL storage without MySQL evidence. | Fail when unavailable. Exercise empty and V4 MySQL schemas, lock races and rollback. |
| P51-02 | Critical | CaAuthorityService.importSignedCert uses the submitted root as trust authority and only checks nonnegative basic constraints. | Pin the root independently and require issuer profile and PKIX validation. Reject alternate roots and invalid usage. |
| P51-03 | Critical | CaIssuanceService flushes SIGNING and SIGNED in the outer transaction. A process crash can erase both. | Persist a separate signing fence before token use. Quarantine uncertain results and verify recovery without a second signature. |
| P51-04 | High | StatusService.generate uses maximum retained number. Only manual generation exists. The current endpoint returns unavailable after a new event. | Durable sequence, locked scheduler, freshness checks, retry, audit, rollback and stale tests. |
| P51-05 | High | CertificateBuilderService adds key identifiers but omits discovery extensions. CA certificate download is PEM only. | Bind OCSP, DER issuer and CRL routes to one configured origin. Decode issued certificate and verify artifacts. |
| P51-06 | High | OCSP checks only one issuer hash mutation in tests. Error and timing branches lack independent coverage. | Verify both hashes, request limits, outages, fresh status after commit and signature checks. |
| P51-07 | High | Default CA bootstrap enables test hierarchy. Production validator checks secrets and CORS but does not require HSM or disable test hierarchy. | Enforce deployment configuration and negative startup tests. |
| P51-08 | High | Phase 5 HTTP round trip uses software keys. Live status fixture uses synthetic metadata. | Verify live enrollment, downloaded chain, revocation, automatic CRL, Java and OpenSSL validation and restart. |
| P51-09 | Medium | LifecycleController stores justification in revocation records. Audit endpoint returns generic details. Existing RA log includes reviewer comments. | Restrict audit access, avoid raw comments and exception messages, check audit counts. |

V4 introduced the issued certificate and issuance attempt tables. V5 is already present in version control and supplies lifecycle columns, audit events, revocation records, CRL history and an unused counter. V6 is an additional Phase 5 migration for indexes and PEM capacity. Keep all six immutable. The initial plan mentions owner revocation, hold and caching but the actual revision uses independent staff, permanent revocation and uncached POST.
