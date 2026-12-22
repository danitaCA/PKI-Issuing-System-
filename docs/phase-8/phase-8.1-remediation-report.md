# Phase 8.1 remediation and release decision

**Hold production release.** The local Phase 8 checkpoint is c248ea7514727da1ee1b733633137490eef2f5b8. Phase 8.1 remains uncommitted. No GitHub push or Phase 9 work. See [plan](phase-8.1-implementation-plan.md) and [acceptance gates](production-acceptance-matrix.md).

## Engineering changes

* Issuance fetches the required enrollment details in one query and reuses one validated issuer certificate for the builder. OCSP reuses parsed issuer material within the request. There is no shared status cache. Approval, key checks, issuer locks, authoritative status checks, journal boundaries and response verification remain in place. No migration or schema version change.
* [Stage timings](performance-profiling-report.md) identify persistence and locking as priorities for investigation. [Before and after](before-after-benchmark-report.md) and [capacity evidence](sustained-capacity-verification.md) show high variability. The final short issuance batch reached 18.94/s. Four-client GOOD OCSP reached 106.52/s at p95 56.36 ms. Neither is production capacity evidence.
* Signed Alpine updates, SHA-256 pins and CI fetching cover both image builds. The lab app and proxy moved from 109 package associations to zero OSV Alpine matches. The npm update removed two high findings. Five moderate development entries and three Spring matches remain. See [triage and limitations](vulnerability-triage-report.md).
* The [external MFA contract](mfa-security-verification.md) is a blocker. No provider was available. The implementation does not yet enforce this contract.

## Verification

[Local CI evidence](ci-execution-report.md) records 153 backend and 30 frontend passes with no failures, errors or skips. A separate benchmark repeat passed. Earlier aborted runs and fixture failures are documented. Local Maven and Vue builds, typecheck and both SBOM generations succeeded. Remote CI and complete supplier image vulnerability coverage are outstanding.

On December 22 both Compose configurations validated. The five-service lab ran the compiled candidate from the successful workload build. The frontend development dependency changed during image verification. The final Vue rebuild and Maven regression package were tested separately. Rebuild from a clean immutable release commit and rescan the exact promotion digests before release.

The fresh MySQL lab started, the app initialized with SoftHSM, and all five containers became healthy. HTTPS enrollment, approval, issuance and retrieval passed. OpenSSL verified GOOD and REVOKED. CRL publication included the revoked leaf about 6.2 s after revocation. Prometheus returned up=1 and live issuance, OCSP and revocation series. Grafana provisioned ten panels. The first fixed wait failed. After changing the check to wait for the tenth visible canvas, ten rendered. The lab reported ready but DEGRADED due to BACKUP_OVERDUE.

Pausing only the test DB changed readiness from HTTP 200 to 503. Following unpause, readiness returned to 200, database health was HEALTHY, DATABASE_UNAVAILABLE and JOB_FAILED resolved, and the repeated lifecycle succeeded through the new CRL. This was a controlled interruption, not measurement of HA or recovery SLA. Historical issuer rollover, checkpoint tampering, unsafe signing refusal and restoration were exercised in the separate Windows integration drill. They were not repeated inside Compose. Physical HSM, external custody, provider MFA, external publication, retention, RPO, RTO, extended load and operational sign-off remain open.
