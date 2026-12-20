# Phase 7 implementation plan

20 December 2026. Verified HEAD and origin/main at 35f98319a77d63dc53ece25c91cc2ae15fa9bc7b with a clean checkout. Inventory covered 238 files including 37 documentation assets, Java services and tests, Vue, Maven, profiles, PowerShell recovery and Compose. Reviewed the Phase 1 architecture and security decisions and subsequent implementation, audit and recovery reports. The requested Phase 7 supersedes old roadmap sequencing.

## Findings

* V1 and V2 store identities, token hashes and configuration. V3 contains enrollment and approvals. V4 binds attempts and leaves to issuers. V5 defines revocations, CRLs, counters and audit events. V6 adds lifecycle safeguards. V7 stores signing reservations. V8 adds generations, incidents and recovery fencing. Preserve applied files and exercise V8 to V9 separately.
* No implemented HMAC chain was found. V5 prev_hash and record_hash are nullable and the four audit write paths do not populate them. The Phase 6 database witness authenticates a snapshot only when separately retained. Do not infer trustworthy history before an independent baseline.
* Actuator and transitive Micrometer are present. No Prometheus registry is present. The health controller reports constant success and the Vue dashboard assumes a connected database. Existing exposure lists info and prometheus. Replace with minimal probes, authorized cached detail and a fixed metric allowlist.
* CrlPublication retries with backoff. ExpirationService runs UTC batches. StatusService verifies issuer-specific signed artifacts and OCSP. PKCS#11 initialization is fail-closed and key handles may be cached. Bound asynchronous checks without generating test signatures every time a probe is read. Preserve startup and signing safeguards.
* RecoveryVault is offline and uses separated AES-GCM archives, a database witness and restricted release. Add governance without creating HTTP filesystem access. Retention locks, actual writers fencing and independent custody require operator controls.
* JWT requests reload roles and lock state. Logout revokes refresh tokens only. Existing logs interpolate identities and exception text. Harden access invalidation, logging and diagnostic exposure. Preserve role separation.

## Sequence

1. Add V9, checkpoints and independent audit verification, recovery compatibility and backup inventory.
2. Implement bounded sampling, alert transitions, protected health, metrics and operational event capture. Harden privileged sessions, configuration and API output.
3. Integrate real Vue status, authorized actions and optional monitoring. Exercise outages on disposable infrastructure and record gaps.
4. Run original and new tests, package, typecheck, build and Git checks. Keep changes local. No Phase 8 work.

## Fresh baseline

Ran backend/verify-mysql.ps1 on Java 21 with MySQL 8, live SoftHSM and OpenSSL. All 133 tests passed, zero failures, errors and skips. Maven package passed. Saved backend/target/phase7-baseline.log locally. Frontend npm run test:unit passed all 27 tests in six files. vue-tsc --noEmit passed and npm run build transformed 138 modules.
