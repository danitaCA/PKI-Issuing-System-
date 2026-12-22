# Local CI evidence, December 22

GitHub Actions was not dispatched and no push was made. The Windows run covers critical workflow steps locally. Remote runner, networked Trivy vulnerability DB, misconfiguration rules, Semgrep, source history and Linux-specific steps have not passed a remote gate. The workflow checks out the tree, builds on Java 21 and Node 24.15, runs MySQL and disposable SoftHSM, checks suite presence and skips, builds runtime images with signed updates and fails on high/critical npm and Trivy advisories. The Windows rollover drill is excluded on Linux. Require its separate evidence before promotion. No artifacts uploaded.

|Command or evidence under backend/target|Observed result|
|---|---|
|backend/verify-mysql.ps1, full81.log|Maven package success in 10 min 16 s. 153 passed, 0 failed, 0 errors, 0 skipped. JaCoCo disabled.|
|Included suites|LiveInteropTest 1, RolloverRecoveryTest 1, SoftHsmPkcs11IntegrationTest 5, MySqlWorkflowTest 18, MySqlMigrationAndPersistenceIntegrationTest 2, FlywayMigrationAndSchemaTest 3, MonitoringTest 7, StatusServiceTest 8, IssuanceCrashRecoveryIntegrationTest 5, ProductionSecurityValidatorTest 4. These counts are subsets.|
|Vue npm run test:unit -- --maxWorkers=2, vue81.log|30 passed, 0 failed, 0 errors, 0 skipped. Repeated after jsdom upgrade.|
|vue-tsc --noEmit and npm run build, vite81.log|Both exited zero. Local Node 24.11.1 differs from workflow.|
|CycloneDX Maven plugin 2.9.1, bom81.log and bom.json|97 components. deploy/maven-advisories.ps1 returned three Spring matches.|
|npm sbom --sbom-format cyclonedx, frontend81.json|Generated. npm audit repeated with five moderate and no high or critical.|
|deploy/scan-images.ps1 and deploy/image-advisories.py|Zero Trivy secret alerts in either lab image. OSV returned no Alpine matches. Full binary coverage outstanding.|
|backend/benchmark.ps1 -SustainSeconds 30 -Profile -Scale|Separate successful repeat82 workload. See [earlier failed runs](before-after-benchmark-report.md).|

Use the [runbook](deployment-runbook.md) and [triage report](vulnerability-triage-report.md). Keep logs, SBOMs, snapshots, credential directories and test keys private. Local ignored evidence is machine-specific.
