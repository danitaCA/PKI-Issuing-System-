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
