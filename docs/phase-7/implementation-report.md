# Phase 7 implementation and verification

20 December 2026. Base 35f98319a77d63dc53ece25c91cc2ae15fa9bc7b. Local changes only. No Phase 8 implementation.

## Delivered work

| Work | Implementation and operating reference |
| --- | --- |
| WP1–2 | Actuator process and issuance probes, bounded asynchronous dependency sampling, a Micrometer allowlist and staff dashboard. See [monitoring](monitoring-architecture.md) and [metrics](metrics-reference.md). |
| WP3 | UTC structured allowlist logger, opaque server-generated request references, internal workflow correlations and a separate audit stream. Request bodies, raw arguments and exceptions are omitted. |
| WP4–5 | Durable alert transitions and acknowledgments, cooldown, role-aware Vue, sample timestamps, real counts, issuer status, archive history and jobs. See [alert policy](alerting-policy.md). |
| WP6 | External sequence-linked HMAC evidence with a database consistency floor and independently pinned minimum. Prior versions had nullable audit hash columns without an implemented chain. An approved initial seal is required. See [custody](audit-checkpoint-architecture.md). |
| WP7 | Separate recovery identity, managed direct children, reauthentication of archive bytes, retention and inventory records, release history and a fenced scheduling script. See [backup governance](backup-governance.md). |
| WP8–9 | Session epochs, refresh revocation, restrictive diagnostic routing, production profile checks, external secrets and documented step-up limitations. See the [security review](security-verification-report.md). |
| WP10–11 | [Fourteen incident procedures](operational-runbooks.md), optional local Prometheus and Grafana Compose profiles, provisioned data source and an eight-panel dashboard. |
| WP12 | V9 adds user session generation, alert state, backup and release inventory, scheduler watermarks and custody floor. Previous migrations remain unchanged. Installation and V8 upgrade exercised on MySQL. |
| WP13–14 | Regression, adversarial checks and an [isolated exercise](operational-failure-exercise.md) covering token logout, issuance failure, CRLs, access checks, checkpoint and backup tampering and recovery. |

## Reproduction

Use the isolated Windows prerequisites in the README. Java 21, Maven, MySQL 8, native SoftHSM 2, OpenSSL, Node and the installed frontend dependencies were used. No production token should be selected.

~~~powershell
.\backend\verify-mysql.ps1
Set-Location frontend
npm.cmd run test:unit
.\node_modules\.bin\vue-tsc.cmd --noEmit
npm.cmd run build
Set-Location ..
git diff --check
~~~

| Verification | Passed | Failed | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| Fresh backend baseline | 133 | 0 | 0 | 0 |
| Fresh frontend baseline | 27 | 0 | 0 | 0 |
| Final backend package | 148 | 0 | 0 | 0 |
| Final Vue tests | 30 | 0 | 0 | 0 |

The backend total includes 18 MySqlWorkflowTest cases, two real MySQL installation and upgrade cases, five direct SoftHSM tests, one live interoperability test, one rollover and operational recovery exercise, six monitoring tests, four independent custody tests, two backup policy tests and eight status service tests. These are selected subsets of the total. The earlier 146-test package and focused checks are not added. The final package completed in 5 minutes 29 seconds. The rollover and failure scenario took 96.58 seconds. Its timed recovery portion took 30.648 seconds. This is a small controlled exercise.

The seven frontend test files passed. Vue TypeScript checking and production bundling passed. Git whitespace checks covered tracked changes and all new paths. The V8 to V9 upgrade and repeat migration check passed. A fresh server-generated correlation id displaced an untrusted client value. Unauthorized access and revoked privileged sessions were rejected.

The initial dashboard typecheck caught an unsupported String.replaceAll call. The final code uses the existing TypeScript target. Review also found that a new verification timestamp could obscure an old snapshot. Age now follows creation time and the regression test checks that a three-day-old snapshot remains three days old after revalidation. Release explicitly closes the restored snapshot's STARTED record.

## Evidence and limitations

The runner saves transient logs under backend/target. phase7-baseline.log and phase7-initial-full.log record the earlier builds. mysql-verification.log and Surefire reports cover the latest run. ceremony-roll.log, ceremony-resume.log, ceremony-restart.log and release.log show the disposable processes. Generated archives, key files and local logs are excluded from the repository.

Compose configuration passed docker compose config --quiet with both optional profiles. The dashboard JSON parsed successfully. The Linux engine was unavailable even outside the sandbox, so no live container scrape, Grafana rendering or retention cycle is claimed. Frontend component tests are separate from browser end-to-end testing.

Independent custody requires read-only verification access and an external current sequence. The development seal files do not establish immutable storage. The database outage is tested by controlled dependency injection. Token logout and archive restoration use real isolated infrastructure. The scheduler wrapper, separate credentials, maintenance fencing, storage ACLs, object retention locks, identity-provider step-up, production HSM controls and external incident response require site-specific deployment and verification. No certification, production availability or SLA guarantee follows from this work.
