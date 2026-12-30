# Phase 9.1 verification · December 30, 2026

**HOLD for demonstration, pilot and production.** See [scope decisions](release-specific-acceptance-matrix.md), [final decision](final-release-decision.md) and [production owners](production-deployment-blockers.md). No candidate package, publishing, push or production tag.

## Changes and evidence

- The [plan](phase-9.1-closure-plan.md) identifies the local checkpoint. Phase 9.1 work remains in the working tree.
- Original FR-050 and the Phase 1 API contract require path validation. The [implementation guide](technical-defense-guide.md) describes the new anonymous route and signed-in UI. No schema change. The live interop retry passed. [Targeted verification](adversarial-verification-report.md) records coverage limits.
- The [finding register](vulnerability-remediation-register.md) retains unresolved Spring applicability and the npm changes. The [supplier review](supplier-vulnerability-disposition.md) records a pinned Grafana replacement and historical inventory. Functional and inventory verification remain separate gates.
- The frontend passed two runs of 32 tests before the dependency refresh and two after it. Typecheck and production build passed. [Reliability evidence](test-reliability-report.md) retains failed attempts. Specialist tests count once within their suite.
- Both isolated and production Compose configurations parsed successfully. No approval follows from configuration validation. See [backup evidence](backup-readiness-verification.md).

## Capacity disposition

Historical [benchmark](../phase-8/before-after-benchmark-report.md) and [capacity verification](../phase-8/sustained-capacity-verification.md) on the shared 16 GB SoftHSM host give 6.80 sequential and 11.97 burst certificates/s. A separate 60-issue interval took 3.169 s (18.94/s). Sustained 10/s remains unproven. GOOD OCSP reached 106.52/s with p95 56.36 ms and p99 61.05 ms. The 25 ms p95 target remains unmet. The revoked run covered 4,700 in 30.334 s. Synthetic 10,000-entry CRL generation took 1,162 ms. Local propagation measured 420.62 ms and further checks reached 1,300.58 ms. The earlier controlled recovery recorded 68.862 s.

These observations support an interactive single-operator rehearsal at one outstanding request, subject to the security gates. They cannot establish production publication, availability, sustained throughput, RPO or RTO. No revised targets or optimization cycle.

The December 30 isolated recovery retry measured 23.621 s through restart and release checks. The earlier measurement remains historical. Neither measurement establishes production recovery performance.

## Full regression and deployment

First full backend run 157 passed and one failed. Second run 158 passed with zero failures, errors or skips. Maven packaged the backend and generated the CycloneDX BOM. Docker built both targets. All five disposable services became healthy. Flyway maximum installed rank was nine with zero recorded failures. The HTTPS exercise observed 404 and 403 boundary checks, authentication, enrollment, approval, issuance, VALID/OK, OpenSSL GOOD, revocation, OpenSSL REVOKED, INVALID/REVOKED and CRL inclusion. The separate rollover test covered the offline ceremony. The live lab database had no backup records and a null verified timestamp. Its sole reported warning was BACKUP_OVERDUE, with ready=true and DEGRADED status.

Prometheus returned up=1. Grafana provisioned ten panels. Its data source returned one issuance, two OCSP operations and one revocation. The first browser run timed out after 120 seconds waiting for the tenth visible canvas. No screenshot from a previous phase counts as evidence.

## Scan scope

The source Trivy run completed without a reported secret finding. Both built images reported zero secret alerts. deploy/image-advisories.py returned no OSV matches for 52 Alpine source packages in the app or 60 in the proxy. This excludes embedded Java and browser libraries. The Maven scan reported ten distinct IDs and npm retained five moderate records. See the register for all twelve Maven associations. The replacement Grafana inventory dropped the previous direct KEV match but retained two high associations. No claim of complete supplier or runtime coverage.

## Dashboard and cleanup

After three canvas timeouts the final browser run verified ten panel titles, nine rendered charts and an explicit No data failure panel corresponding to a confirmed absent failure series. See the reliability report. The disposable Compose stack and volumes, lab credentials and three isolated database directories were removed. The fresh stack never received a verified backup. A complete deployed backup and dashboard transition remains an open gate.
