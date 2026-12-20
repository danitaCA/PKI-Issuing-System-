# Operational metrics

Spring Boot supplies Micrometer through Actuator. The project has no native Prometheus registry dependency. The [text exposition](https://prometheus.io/docs/instrumenting/exposition_formats/) adapter reads a deliberately restricted set of Micrometer timers, counters and gauges. It exports no arbitrary application, JVM or request labels. Process counters reset on restart. No metric uses user identities, subjects, serials, host paths, CSR contents, exception messages or token values.

| Prometheus family | Unit and interpretation |
| --- | --- |
| pki_operation_seconds_count, pki_operation_seconds_sum | Calls and cumulative elapsed seconds by operation and outcome. Divide rates to obtain mean latency. Durations include service processing. |
| pki_failures_total | Events by fixed kind. Includes sampler, database, audit, HSM, denial and failed operation events. May count several observations of a persistent fault. |
| pki_issued, pki_active, pki_revoked, pki_expired | Database certificate inventory totals and lifecycle counts at the last sample. |
| pki_enrollment, pki_pending | All enrollment requests and requests in PENDING_REVIEW. |
| pki_journal | Reservations missing matching issuer/request certificate or signed PEM. Full reconciliation remains offline. |
| pki_propagation_seconds | Age in seconds of oldest pending revocation without a covering CRL. Zero if none. This is a backlog gauge, not client receipt latency. |
| pki_crl_remaining_seconds | Minimum remaining lifetime over observed serving issuers with published CRLs. Negative may indicate expiry. Minus one is also used for no publication. Inspect issuer detail to disambiguate. |
| pki_hsm_available, pki_ready | Sampled provider initialization and issuance readiness flags. A live key probe can fail despite an initialized provider. |
| pki_backup_age_seconds, pki_backup_verified | Seconds since creation of the newest verified archive and flag for an eligible verified set. Minus one age if none. Reverification does not replace the original snapshot time. Check inventory timestamps too. |
| pki_sample_unixtime | Last complete sample time in Unix seconds. Treat an old sample or a missing series as unknown regardless of its values. |
| pki_pool_active, pki_pool_idle, pki_pool_pending, pki_pool_max | Hikari connections and waiting threads from available registry gauges. Pool labels are aggregated. |

Timers use enrollment, approval, issuance, revocation, begin, stage, activation, retire, abandon, compromise, keygen, hsm_sign, key_probe, crl, ocsp, expiration and publication operations. Outcomes include ok, failed, hsm, database, policy, malformed, unauthorized, unchanged and skipped. An unchanged scheduled CRL check did not sign. OCSP status is the outer protocol result of requests reaching the responder. A successful response may contain revoked or unknown. A thrown responder failure is counted as a failure before controller translation. Use pki_revoked for unique inventory, since an idempotent HTTP operation can be repeated. No per-issuer labels are needed. The staff dashboard provides issuer detail.

Example local queries

~~~promql
sum by (outcome) (rate(pki_operation_seconds_count{operation="ocsp"}[5m]))
sum(rate(pki_operation_seconds_sum{operation="issuance"}[5m])) / sum(rate(pki_operation_seconds_count{operation="issuance"}[5m]))
time() - pki_sample_unixtime
~~~

The process-local signal window tracks at most 10,000 recent issuance failures. The dashboard and alert subsystem rely on database sampling and do not query Prometheus.
