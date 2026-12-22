# Production acceptance matrix

Release decision **hold**. Source criteria are Phase 1 SRS section 7 and chapter 10. No exception or residual risk has been approved.

|Requirement|Classification|Evidence or closure condition|
|---|---|---|
|Physical PKCS#11 and HA|Requires production infrastructure|Qualify device, firmware, session contention, operator quorum and failover. Software tokens cover integration only.|
|Vendor HSM backup and recovery|Requires production infrastructure|Perform vendor-supported restore under split custody and verify key identity.|
|HSM certification|Blocked by unavailable dependencies|Obtain applicable policy, module certificate, validated firmware and operating mode evidence.|
|Independent immutable checkpoints|Requires production infrastructure|Reconcile authenticated heads with a separately administered append-only service. Test deletion and rollback.|
|Backup retention|Requires production infrastructure|Verify locked retention, offsite replication, expiry and restore under separate credentials.|
|Privileged MFA|Blocked by unavailable dependencies|[Federation contract and tests](mfa-security-verification.md) require identity infrastructure and backend enforcement.|
|Production network|Requires production infrastructure|Validate ingress, egress, segmentation, TLS trust, management boundaries and secret rotation.|
|External publication|Not measured|Verify DNS, TLS, CDP, AIA and OCSP from independent relying parties and during rollover.|
|Development issuance at least 10/s|Not achieved|Short bursts cannot establish sustained capacity. See [measurements](before-after-benchmark-report.md).|
|Production issuance at least 50/s|Requires production infrastructure|Repeat with hardware custody, production approval mix and durability.|
|OCSP 500/s at p95 ≤25 ms and p99 ≤50 ms|Not achieved|Loopback samples below target throughput. No capacity extrapolation.|
|Validation p95 ≤50 and p99 ≤100 ms at 100 clients|Not measured|Require dedicated validation HTTP test.|
|CRUD p95 ≤100 ms at 50 clients and CSR parsing p95 ≤20 ms|Not measured|Low concurrency and combined submission measurements only.|
|CRL within 10 s at 100,000 entries|Not measured|Smaller scale checks cannot establish the limit.|
|99.9% business-hours availability|Requires production infrastructure|Define calendar and track successful eligible requests over agreed reporting periods.|
|RPO ≤1 h|Not measured|Compare latest verifiable restore point across DB, token and external checkpoints against failure time.|
|RTO ≤4 h|Not measured|Time total outage through independently approved restoration, reconciliation and validated publication.|
|Supply chain|Not achieved|[Advisory register](vulnerability-triage-report.md). Require patched builds, supplier scans and signed release provenance.|
|Remote CI|Not measured|Require green protected-branch run and separate Windows recovery gate.|
|Operational readiness|Requires production infrastructure|Exercise on-call escalation, incident response, alerts, change approval, rollback and recovery with named owners.|

Any exception requires signed scope, accountable owner, compensating controls, expiry and independent security and CA policy approval. No exception changes the measured result.
