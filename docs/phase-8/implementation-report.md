# Phase 8 implementation and verification

The Phase 8 checkpoint is c248ea7514727da1ee1b733633137490eef2f5b8. The subsequent [Phase 8.1 assessment](phase-8.1-remediation-report.md) supersedes the release decision and adds profiled measurements, signed container updates and explicit acceptance gates. Historical results below refer to Phase 8.

Status is partial. Do not promote the lab or start Phase 9. Changes remain local. This report separates measurements on different builds.

## What changed

|Area|Implementation and evidence|
|---|---|
|WP1, WP17|Docker Desktop Linux recovered. [Monitoring evidence](monitoring-verification.md) records five live services, signed HTTPS traffic, authenticated time series and the rendered dashboard. The lab uses a synthetic root. The separate native rollover and restore ceremony is not an end-to-end production ceremony.|
|WP2–4|[Loopback benchmark](performance-benchmark-report.md), [capacity limits](capacity-analysis.md) and [requirements](non-functional-requirements-verification.md). The original local sample missed issuance and OCSP objectives.|
|WP5|Issuer and revocation query plans, deterministic bounded certificate pages and eager profile fetch. No demonstrated need for an added index or schema revision. Flyway remains V9.|
|WP6–8|Immediate busy rejection, workflow timers, bounded HTTP and database settings, no implicit library fallback, timeout recovery test and [failure exercises](resilience-verification-report.md). The issuer lock and journal remain authoritative.|
|WP9–12|[Deployment boundaries](deployment-architecture.md), [runbook](deployment-runbook.md) and [release gates](production-security-checklist.md). The TLS proxy protects administrative traffic and does not forward management routes. The backend ignores untrusted forwarding headers. External privileged MFA remains mandatory.|
|WP13–14|[Supply chain](supply-chain-security-report.md), updated dependencies, reproducible scans and .github/workflows/verify.yml. The workflow has not been run on GitHub. Windows-only recovery remains local.|
|WP15–16|Separate rollback and recovery procedures, limited container resources and retention. No annual availability, production hardware or certification claims.|

## Verification record

- Git starting point 9825cce, one local checkpoint above 86891bd. The baseline Windows package at 2026-12-20 21:55:44 EAT completed 148 tests, zero failures, errors or skips. Baseline Vue passed 30 with no failures or skips.
- First post-change Windows package at 2026-12-21 14:00:08 EAT completed 152 tests with zero failures, errors or skips. This includes real MySQL clean/upgrade, 18 MySQL workflow tests, live SoftHSM, OpenSSL, Java PKIX, interruption and rollover recovery. The first Docker and benchmark evidence used the earlier dependency generation.
- The final frontend lockfile passed 30 tests in 7 files, zero failed, errored or skipped. vue-tsc --noEmit and npm run build succeeded. No frontend tests are counted as benchmark operations.
- The intermediate dependency candidate was stopped deliberately after the first 33 tests passed, because the SBOM audit identified newer patch levels. That run is excluded. The final package includes a separate cancellation regression.
- The patched Windows package completed at 2026-12-21 15:41:43 EAT with **153 passed, 0 failed, 0 errored, 0 skipped**. This includes the new cancellation test. The package SHA-256 before the independent benchmark repackaged it was A50C72D2AA49BE532D8B47FE5FEC22627D2A6BA78669377AE805B4CF2C566627. The full process used JDK 21, JAVA_TOOL_OPTIONS set to `-Xmx512m -XX:ActiveProcessorCount=3 -XX:+UseSerialGC -XX:TieredStopAtLevel=1` and backend/verify-mysql.ps1. The ignored local log is backend/target/final8.log.
- The final separate workload succeeded on December 21 at 15:49:12 EAT. [62 measured batches](benchmark.csv) include 4100 sustained signed status checks. The JAR hash remained unchanged. The extended test driver alone changed after packaging to account for scheduler-owned pool connections.
- The patched Docker deployment repeated HTTPS lifecycle verification, application metric collection and database interruption. The observed readiness sequence was 200, 503, 200.
- Read the individual reports before extrapolating. Host memory pressure, slow persistent storage and network failures affected startup, dashboard migrations and scanner reliability. The lab has no production capacity guarantee. The first package, first benchmark, outage drill and final source must not be treated as a single uninterrupted production deployment.
