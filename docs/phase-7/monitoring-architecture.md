# Monitoring architecture

The Spring Boot monolith samples dependencies on a dedicated scheduler and a single daemon worker. The worker never queues concurrent samples. The default first check is after 10 seconds, then every 30 seconds. Override app.ops.initial-ms, period-ms, timeout-ms and stale-seconds under the app.ops prefix. The default wait is four seconds, capped at ten. The worker is interrupted on timeout. Native calls may outlive interruption. A stuck worker prevents further samples and the last reading ages out after 90 seconds. The separate publication and expiry scheduler continues independently.

## Interfaces

| Interface | Audience and behavior |
| --- | --- |
| GET /api/v1/system/health | Minimal process response only. No environment, version or dependency details. |
| GET /actuator/health/liveness | Application process availability. Do not restart because a shared database or HSM failed. |
| GET /actuator/health/readiness | Spring readiness state plus cached operations indicator. Before the first successful sample, unavailable or stale returns DOWN. |
| Other /actuator paths | Denied, including aggregate health. No exposed environment, loggers, heap dumps or arbitrary meters. |
| GET /api/v1/operations | Admin, officer or auditor. Includes previous samples, incident history, job watermarks, archive inventory and exercises. |
| POST /api/v1/operations/verify | Staff can verify the independently sealed prefix. No creation privileges. |
| POST /api/v1/operations/alerts/{id}/acknowledge | Admin or officer, excluding any auditor. Records the authenticated actor. No manual close. |
| GET /api/v1/operations/metrics | Authorized staff or dedicated bearer credential valid only on this GET path. |

The UI refreshes every 30 seconds. Unknown values remain unknown. Database failures can prevent staff authentication and history retrieval. Use the minimal probes and host monitoring in that case. A stale cached page must not be used to approve changes.

Readiness requires an eligible active issuer, an accessible matching token key, unrestricted recovery, no unresolved journal and successful required custody verification. The software test provider cannot establish PKCS#11 readiness. Missing optional custody degrades visibility. CRL, backup, job and OCSP issues can degrade the system while issuance is still technically possible. Consult the [runbooks](operational-runbooks.md) before continuing. A probe is a snapshot. Signing independently rechecks authorization, locked issuer state, key binding and recovery controls.

The monitor reads a live token handle and corresponding public certificate for each serving issuer. It verifies the latest signed CRL and inspects validity and pending revocation coverage. OCSP eligibility combines local signer state, validity margin and observed failures. It does not constitute an external OCSP request. Use the live OpenSSL drill for protocol verification. An HSM authentication failure during provider construction can prevent startup entirely. Monitor host startup failures and HSM_AUTH_FAILED logs externally.

## Logging and administrative security

Logback serializes UTC JSON lines with fixed event classification, severity, operation, outcome, server-generated request id and optional numeric workflow reference. It discards arbitrary arguments, paths, exception text, stack traces and arbitrary MDC fields. PKI_LOG_LEVEL adjusts verbosity. The response carries X-Request-ID. Related enrollment, approval and issuance activity can be linked by internal request id. Rollover uses issuer ids. Offline backup and recovery use a checkpoint UUID. CLI stdout contains custody information and must be restricted. Security audit_events remain separate. The console format intentionally offers less diagnostic detail. Protect Maven reports and crash files separately.

JWT requests reload user state, role membership and session epoch. Logout, refresh replay, role or account edits and administrative locks revoke refresh tokens and increment the epoch. Pre-V9 JWTs lack the epoch and require sign-in. In-flight authorized work may complete. The current bearer and sessionStorage design exposes tokens to same-origin script compromise. Keep dependencies patched, eliminate unsafe HTML and deploy a restrictive CSP at the SPA origin. The API policy alone cannot protect a separately hosted SPA. No proof of MFA or step-up capability exists. Enforce privileged reauthentication at an identity-aware gateway and preserve independent ceremony approval. Do not use a confirmation dialog as identity proof.

CSRF is disabled for stateless Authorization headers. Reassess before enabling cookie credentials. Use explicit HTTPS CORS origins in production. Spring security defaults and the API CSP protect API responses. No runtime configuration editor or HTTP backup filesystem API was added. Deploy production with prod alone, no dev or test overrides, TLS-verified MySQL, bootstrap off, independently provisioned public root fingerprint and HTTPS origin. Configure DB_USER, DB_PASSWORD, PKI_DB_URL including sslMode=VERIFY_IDENTITY, JWT_SECRET, SOFTHSM2_PIN, CORS_ALLOWED_ORIGINS and custody variables from a protected deployment environment. Keep offline database accounts out of the application environment. Rotate secrets during a fenced window. End sessions and replace the JWT key on every node together, reauthenticate token sessions after PIN changes, and rotate the scrape file and server credential in the same window. Preserve old backup keys and historical verification capability under escrow.

## Optional local monitoring

The existing Vue dashboard is the administration plane. Prometheus provides trends and Grafana is read-only visualization. Use dedicated local test secrets and a host-only network. Each container has a 512 MiB limit. Reserve additional Docker overhead, 512 MB for metrics by default and separate space for Grafana. Set PKI_METRICS_RETENTION and PKI_METRICS_SIZE for the local time and size limits. Both UIs bind only to IPv4 loopback. Secure access to the workstation. Prometheus itself has no UI password in this local profile.

1. Put a random bearer secret of at least 32 characters and a different strong Grafana admin password in separate protected files outside the repository. Set PKI_SCRAPE_FILE and PKI_GRAFANA_FILE to their absolute paths. Set PKI_SCRAPE_TOKEN on the application only. Do not put secret contents in Compose or source control.
2. Confirm host.docker.internal:8080 reaches only the isolated development service. The local scrape uses HTTP. Require TLS and network policy outside isolated development. Review and pin approved images before deployment.
3. From the repository root validate and start only the selected services.

~~~powershell
docker compose -f docker-compose.yml -f monitoring/compose.yml --profile monitoring --profile visualization config --quiet
docker compose -f docker-compose.yml -f monitoring/compose.yml --profile monitoring --profile visualization up -d prometheus grafana
~~~

Inspect the issuing-ca target at http://127.0.0.1:9090/targets and the provisioned operations dashboard at http://127.0.0.1:3001. Sign in as admin with the supplied secret. A missing exporter series is unknown. Check the age of the sample before acting. Omit the visualization profile and grafana service to run only Prometheus. Both file variables must still resolve while parsing the overlay.

~~~powershell
docker compose -f docker-compose.yml -f monitoring/compose.yml --profile monitoring --profile visualization stop grafana prometheus
~~~

Do not bring down the shared database stack or remove its volumes. Monitoring is optional. See the [Spring Boot probe guidance](https://docs.spring.io/spring-boot/3.3/reference/actuator/endpoints.html) and [Prometheus scrape configuration](https://prometheus.io/docs/prometheus/latest/configuration/configuration/).
