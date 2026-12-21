# Live monitoring evidence

Docker Desktop 4.91.0 on Windows, Linux engine 29.8.0. The first startup command timed out, but the engine subsequently answered. Registry TLS timeouts, container DNS failures, a port conflict and noncanonical Hikari property names were real deployment obstacles. The verified lab used the pinned Alpine APK set installed with the base image signature store, Spring JSON settings and ports 18443 and 13001 on loopback. Both Compose variants validated. The development stack ran MySQL 8.0.36, the packaged application with SoftHSM 2.7.0, nginx, Prometheus v3.5.0 and Grafana 12.3.1. No production credentials or offline root were mounted.

## Observations on December 21 UTC

- Promtool check config passed. The job reported up=1. An unauthenticated GET from inside the collector returned 401. TLS edge requests without a client identity returned 404 for metrics and 403 for admin. Public issuer discovery returned 200.
- At 11:26:53 the TLS exercise authenticated the administrator, then created and authenticated distinct requester and RA identities. At 11:27:01–11:27:10 submission returned 201, approval 200, issuance 201, download 200. OpenSSL verified the issuer-anchored leaf and signed GOOD response. Revocation returned 200, signed status changed to REVOKED and the automatically published CRL contained the serial. This lab check trusts the fetched subordinate explicitly. The separate Windows integration exercises full path validation.
- Before traffic the collector had no successful issuance, OCSP or revocation series. After traffic counts were 1, 2 and 1. During a controlled collector stop the whole exercise succeeded again at 11:30:37–11:30:45. After restart counters became 2, 4 and 2. Application availability on monitoring loss does not establish external alert delivery.
- Authenticated Grafana queries through the provisioned pki-prom data source returned ten panels, up=1 and 24 samples in two minutes. A headless Chrome run rendered ten canvases including readiness, issuance, failure counts and connection pressure. Startup took many minutes under host pressure. A first attempt at tuning limited Grafana to one SQLite connection and stalled at migration. That setting was removed. The revised configuration permits four and places disposable data on tmpfs. SQLite lock warnings affected internal jobs. The screenshot precedes subsequent single-writer tuning.
- One docker stats sample during startup showed Java 318.6 MiB (1.33% CPU), MySQL 341.8 MiB (1.16%), Prometheus 74.8 MiB (0.03%), Grafana 34.79 MiB (0.8%) and nginx 3 MiB (0%). This is a snapshot, not a sizing guarantee. Prometheus retains at most two days or 128 MB. Container local logs rotate at three 10 MB files for the shared service template. Use separate audit retention.

![Live ten-panel dashboard](dashboard.png)

## Patched deployment

The rebuilt app and proxy were started from empty database and token state. On December 21 at 12:52:39–12:52:54 UTC the pinned TLS run again returned 404 for metrics and 403 for administration without a client identity. The authenticated workflow returned 201 for enrollment and issuance, 200 for approval and revocation, verified both signed OCSP states and found the leaf in the published CRL. Grafana initially rejected a missing temporary data directory. Using the existing writable /tmp in the lab resolved this. Grafana reported all modules healthy at 12:54:24. Its API showed ten panels, up=1, 22 samples in two minutes and operation totals of one issuance, one revocation and two OCSP checks. The subsequent MySQL exercise is recorded in the [resilience report](resilience-verification-report.md).

At 12:56:13–12:56:24, after database recovery, the TLS exercise again passed and all five containers were healthy. Grafana returned 23 samples in two minutes, four successful OCSP operations, two issuances and two revocations. Chrome rendered ten canvases. Readiness was up but the application still had sampler and backup alerts. This distinction is intentional.

![Post-recovery dashboard on the patched build](dashboard-recovery.png)

## Repeat

Follow deployment-runbook.md. Run node deploy/dashboard.mjs after Grafana finishes migrations. To reproduce the browser check on the test host with Chrome, install playwright-core@1.55.1 with npm install --prefix backend/target/ui8 --ignore-scripts, then run node deploy/dashboard.mjs --render. Open the resulting backend/target/dashboard8.png. Use the same PKI_FILES directory as the disposable stack. Keep this browser test on loopback. Production still requires independent alert routing, database and vendor telemetry, retention and failover verification.
