# Production deployment blockers

Every item below remains a release gate. Record named approver and evidence for each closure.

- Complete [finding dispositions](vulnerability-remediation-register.md), independent security review, supplier support, license review and release-digest scanning.
- Enforce privileged MFA and operation-bound reauthentication, including recovery, refresh, session revocation and separation of duties.
- Qualify physical HSM model, firmware, approved mode, non-exportability, failover and vendor-supported quorum restore. Witness root trust and compromise ceremonies.
- Establish external immutable checkpoint custody, independent backup key custody, verified backup scheduling, retention lock and restoration reconciliation.
- Approve private network segmentation and secret provisioning. Verify external CDP, AIA, OCSP and historical issuer distribution with actual relying parties.
- Demonstrate sustained production issuance ≥50/s, OCSP 500/s with p95 ≤25 ms and p99 ≤50 ms, validation and CRL scale requirements and 99.9% availability under the agreed calendar.
- Establish RPO ≤1 hour and RTO ≤4 hours with actual operator, device, storage and publication dependencies. Clear the backup assurance gap with genuine evidence.
- Require green protected remote CI, signed provenance, rollback plan, independent operational drills and formal CA owner acceptance.

## Phase 9.1 evidence owners

|Accountable role|Required environment and verification|Acceptance record|
|---|---|---|
|CA custodians and HSM vendor|Physical cluster and independent recovery device. Witness approved-mode operation, failover, quorum restore and signing continuity.|Model, firmware, vendor procedure and signed ceremony logs|
|IAM owner|Production identity provider. Exercise privileged MFA, session termination and recovery.|Approved role matrix and authentication evidence|
|Independent audit custodian|External checkpoint service with separate administration. Reconcile seals and detect gaps.|Signed reconciliation and separation of duties review|
|Recovery custodians|Separate backup keys and retention-locked offsite storage. Exercise scheduled verification, retention and isolated recovery.|Immutable receipts, restore reconciliation and measured RPO and RTO against SRS|
|Network owner|Segmented production network and publication endpoints. Verify TLS, reachability, freshness and failover.|Approved topology and external CRL and OCSP reports|
|SRE lead|Production-equivalent HSM, database and redundant hosts. Measure sustained load, loss of a node and availability over the agreed window.|Raw percentiles, throughput and availability against original targets|
|Security lead|Independent assessment environment and supported dependencies. Review open advisories and commission retest.|Independent findings, closure evidence and digest-specific dispositions|
|Release engineer|Protected remote CI and artifact registry. Repeat full tests, scans and provenance validation.|Green run for exact revision, signed SBOM and artifact digests|
