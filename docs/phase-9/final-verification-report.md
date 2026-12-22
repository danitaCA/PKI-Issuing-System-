# Verification record · December 22, 2026

Windows, Maven on Java 21, MySQL 8.0.45 disposable schemas, SoftHSM, Git OpenSSL and Docker Desktop Linux amd64. Source tree for the application matches 9da3f62. Local logs below are excluded from Git. No hosted CI run or uploaded artifacts.

|Execution|Passed|Failed|Errored|Skipped|Evidence|
|---|---:|---:|---:|---:|---|
|Maven *Test via backend/verify-mysql.ps1|153|0|0|0|backend/target/full9.log, package BUILD SUCCESS in 15 min 46 s|
|Final Vue run, 7 files|30|0|0|0|backend/target/vue9retry.log, npm run test:unit -- --maxWorkers=1|

The first Vue run completed 28 tests and logged one worker startup timeout. The entire retry passed. Maven reported a forced Surefire fork exit after 30 seconds during shutdown. See the 20-20-50 dumpstream. No failed assertion was recorded. The clean exit remains unresolved. Repeat under isolated resources before accepting build stability. Do not sum retries or specialist tests into the totals.

## Functional evidence

- Included suites cover Flyway (3), MySQL migration and persistence (2), MySQL workflow (18), live SoftHSM (5), OpenSSL and Java PKIX (LiveInteropTest, 1), issuance crash recovery (5), StatusService (8), monitoring (7), production configuration (4), rollover and recovery (1). Other suites cover authorization, enrollment, accounts, policy, parsing and services.
- RolloverRecoveryTest passed in 233.9 s. recovery-time.txt recorded 68,862 ms from the restore call through the restarted process, including negative reconciliation and release checks. The isolated restored schema reported RESTORED and one verified exercise. The new process generated CRL 2 and OpenSSL verified the next leaf against the test chain. HSM loss, independent seal modification and compromised issuer behavior were exercised within the same test. This does not establish a business recovery point or end-to-end outage time.
- Typecheck and Vite production build exited zero. The separate Maven dependency tree succeeded. A combined invocation misparsed the output filename. Standalone CycloneDX generation succeeded and the fresh Maven OSV query returned the same three matches. The npm audit returned five moderate, zero high and zero critical. No assertion of overall vulnerability absence.
- Both Compose overlays validated. Rebuilt app and proxy started with MySQL, Prometheus and Grafana. All five healthy. HTTPS issued one synthetic leaf. OpenSSL verified GOOD, then REVOKED. The verified CRL contained the revoked leaf roughly 6.1 seconds after revocation. Grafana rendered ten canvases, the CA target was up with 24 samples over two minutes, and dashboard queries returned two OCSP, one issuance and one revocation success.
- At 17:39:40 UTC the lab showed Flyway rank 9 with no unsuccessful migrations and zero backup rows, latest verification NULL. CRL operation failed at 17:39:48.961 then succeeded at 17:39:51.149 and 17:40:27.466. The initial sampled status included CRL_STALE, CRL_PUBLICATION and BACKUP_OVERDUE. CRL_STALE resolved first. The 300-second recent failure indicator is independent of successful publication.
- Trivy secret scans returned zero alerts on both rebuilt images. OSV returned zero matches on 52 app and 60 edge Alpine source versions. [Supplier evidence](infrastructure-security-report.md) records the narrower coverage elsewhere. No remote CI or independent offensive tests. No dedicated new adversarial suite. The earlier [performance samples](../phase-8/before-after-benchmark-report.md) and [database outage](../phase-8/phase-8.1-remediation-report.md) are historical, not repeated load evidence.
- At 17:45:27 UTC the sampler reported both CRL alerts RESOLVED, database HEALTHY, ready true and only BACKUP_OVERDUE open. The initial CRL operation failure was transient. Its exact cause was not confirmed. No alert was muted or acknowledged.
