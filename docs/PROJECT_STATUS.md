# PKI Issuing CA System · engineering handover

**Feature freeze in force. Controlled demonstration HOLD. Restricted pilot HOLD. Production HOLD.** The planned implementation ends at Phase 9.1. No release candidate, publication or production tag is authorized. This is internal engineering evidence, without independent certification.

## Where to start

|Question|Authoritative starting point|
|---|---|
|What remains open and who owns it?|[Maintenance register](SECURITY_MAINTENANCE_REGISTER.md) and [release criteria](phase-9/release-specific-acceptance-matrix.md)|
|How do I reproduce a lab workflow?|[Technical handover](TECHNICAL_HANDOVER.md) and [deployment runbook](phase-8/deployment-runbook.md)|
|How does the implementation work?|[Developer mastery guide](DEVELOPER_MASTERY_GUIDE.md) and [original requirements](phase-1/02-srs.md)|
|Where is the evidence?|[Closure report](phase-9/phase-9.1-closure-report.md), [test history](phase-9/test-reliability-report.md) and [traceability](phase-9/requirements-traceability-matrix.md)|
|Who can approve deployment?|[Decision](phase-9/final-release-decision.md) and [required operational evidence](phase-9/production-deployment-blockers.md)|

### Baseline and change control

The local implementation checkpoint is **39d51526f4eeab30c0d0a4a9161ece0aea102376**, directly after be7d7ea88808c694cd9ea03c79f7a47a7cb680b4. The subsequent handover is documentation only. Use `git log -2 --oneline` and `git status --short --branch` for the current checkout. Historical phase documents describe their own checkpoints. Use this page for current status.

Only confirmed security remediation, correctness fixes, test reliability, dependency maintenance, outstanding acceptance requirements and documentation corrections are in scope. Link each change to its defect or requirement, preserve security controls, record failed attempts and attach regression and rollback evidence. Review trust, key, identity and persistence changes with the accountable owners. Only an authorized decision based on new evidence can change a HOLD.

## Delivered scope

|Completed engineering work|Implemented capabilities|
|---|---|
|Phases 1–2|Requirements, architecture, application foundation, accounts, authentication and role checks|
|Phases 3–4|Profile-based CSR enrollment, RA review, CA key integration and X.509 issuance|
|Phases 5 and 5.1|Certificate lifecycle, revocation, CRL, OCSP, security review and regression controls|
|Phase 6|Issuer generations, rollover, signing recovery and isolated encrypted recovery exercises|
|Phase 7|Operational monitoring, alert handling, audit checkpoints and governance|
|Phases 8 and 8.1|Deployment, resilience, capacity measurements, dependency review and optimization|
|Phases 9 and 9.1|Internal assessment, targeted maintenance, local certificate validation API and UI, supplier inventory and tier decisions|

Completion describes delivered engineering work. Outstanding requirements retain their original thresholds.

## Evidence inspected at handover

The following are saved December 29–30 Phase 9.1 results. The checkpoint review did not rerun the full application suites. Raw logs and inventories stay in ignored backend/target when available and must be regenerated on a clean checkout.

- First focused run had a database connection timeout and a missing CSR. Standalone validation tests passed five cases. Full run A passed 157 of 158, with one recovery readiness failure. After the bounded readiness check, run B passed **158/158**, zero failures, errors or skips and successful Maven packaging. See full91a.log and full91b.log. Focused tests are included in the suite total.
- Frontend passed **32/32** twice before and twice after dependency refresh. vueFinal91-1.log and vueFinal91-2.log cover the updated tree. Typecheck and production build passed. Historical worker and JVM shutdown issues still require repeatability evidence.
- Live SoftHSM, Java PKIX and OpenSSL checks covered issuance, damaged signature rejection, issuer binding, local status, revoked OCSP response and CRL inclusion across the relevant tests. Physical HSM and independent external interoperability remain open.
- Five lab services were healthy. MySQL reached Flyway rank 9 with no failed migration. The HTTPS exercise covered access boundaries, enrollment, approval, issuance, VALID/OK, revocation, INVALID/REVOKED and publication. Prometheus reported up=1. Three render attempts timed out. The final check verified ten titles, nine visible charts and one explicit empty failure panel confirmed by Prometheus.
- The recovery test verified the backup at 12:18:13 UTC on December 30. Restore through restart and release checks took 23.621 seconds. The deployed database had **zero** verified backups and correctly reported BACKUP_OVERDUE. Readiness remained true with degraded status. Test-schema age evaluation is separate from the deployed alarm lifecycle. The disposable stack and databases were removed.
- Saved Trivy reports recorded no secret alerts in the source, app or proxy. Alpine checks returned no matches for 52 app and 60 proxy coordinates. Maven reported ten distinct IDs, npm five moderate records and the current supplier comparison 379 package/advisory associations. These counts have different units and cannot be added to estimate vulnerabilities.

## Limits and decisions

[Measured performance](phase-8/sustained-capacity-verification.md) on shared infrastructure included 6.80 sequential and 11.97 burst issues/s. A separate 60-issue run at 18.94/s lasted only 3.169 seconds. GOOD OCSP reached 106.52/s with p95 56.36 ms and p99 61.05 ms. A 10,000-entry CRL took 1,162 ms. Sustained throughput, larger CRLs, availability, client latency and production recovery objectives remain open. See [original gates](phase-8/production-acceptance-matrix.md).

|Category|Decision and grounds|
|---|---|
|Isolated demonstration|HOLD pending applicable dependency dispositions, targeted security assurance and deployed recovery evidence. Only disposable engineering verification is appropriate.|
|Restricted pilot|HOLD including identity, trusted custody, independent assurance, scoped load and rollback requirements.|
|Production|HOLD including qualified devices, independent immutable storage, external publication, protected CI, sustained capacity, availability, RPO and RTO.|

Prioritize critical and high dependency dispositions and independent review, then witnessed backup-alert and trust lifecycle evidence. Keep production infrastructure gates separate. No exception or risk acceptance has been recorded.
