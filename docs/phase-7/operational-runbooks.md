# PKI operations runbooks

For BACKUP_OVERDUE, verify qualified backup records and the independent witness before declaring recovery capability. See [current evidence](../phase-9/infrastructure-security-report.md) and [backup procedures](backup-governance.md).


Use UTC and server-generated request references throughout. Record incident owner, scope, onset, actions, observations and closure in independently retained records. Never include secrets, bearer headers or raw CSRs in tickets. Acknowledgement assigns handling responsibility only. Confirm recovery on at least two samples and the relevant client protocol before closing an incident. An unavailable database or startup failure can prevent local alert creation. Use host and external monitoring in parallel.

Consult the [alert policy](alerting-policy.md), [rollover procedure](../phase-6/ca-rollover-ceremony.md), [compromise procedure](../phase-6/ca-compromise-response.md), [recovery procedure](../phase-6/disaster-recovery-runbook.md), [V9 governance changes](backup-governance.md) and [independent custody instructions](audit-checkpoint-architecture.md).

## HSM unavailable · Critical

- **Detection.** HSM_UNAVAILABLE, KEY_UNAVAILABLE, HSM_AUTH_FAILED or a failed startup with that event.
- **Containment.** Fence all affected signing nodes. Stop PIN retries to prevent lockout.
- **Diagnostics.** Compare slot and token identity with the ceremony record. Check provider startup, session exhaustion and key correspondence. Distinguish maintenance from lost custody.
- **Authorized recovery.** Two custodians restore authenticated access to the original partition. Use approved vendor failover or isolated token recovery only.
- **Verification.** Check a matching handle, PKCS#11 challenge under ceremony control, issuance readiness and both CRL and OCSP signatures.
- **Escalation and suspension.** Escalate to key custodians and incident lead immediately. Suspend for any missing, mismatched or uncertain key.

## Database unavailable · Critical

- **Detection.** Probe DOWN, database failure counter rising, pool starvation or unavailable staff history.
- **Containment.** Stop writers and fence competing primaries. Preserve transaction logs and the external seal register.
- **Diagnostics.** Check network, TLS trust, storage, connection pool, replication lag, server load and clock. Do not infer database loss from pool exhaustion alone.
- **Authorized recovery.** DBA restores connectivity or promotes only the reconciled authoritative primary under incident approval.
- **Verification.** Check V9, restricted state, latest seal, journal, revocation and CRL counters, then sample readiness. Expect deferred database alert after reconnect.
- **Escalation and suspension.** Call DBA and security officer. No issuance without durable state or with an unknown high-water mark.

## Certificate issuance failing · Critical

- **Detection.** ISSUANCE_FAILURES or nonzero failures for the issuance timer.
- **Containment.** Pause automatic retries and retain the request id. Preserve reservations.
- **Diagnostics.** Separate policy rejections from HSM, database and custody errors. Inspect request approval, profile, issuer age, validity and cutoff.
- **Authorized recovery.** RA corrects invalid submissions. Officer and DBA reconcile any ambiguous journal entries before retrying a specific request.
- **Verification.** Check a single approved test request, its unique serial, issuer, certificate path and journal completion.
- **Escalation and suspension.** Escalate repeated dependency faults to PKI lead. Suspend on any uncertain signing outcome or identity mismatch.

## CRL publication failing · Critical

- **Detection.** CRL_PUBLICATION, publication job failures or repeated CRL timer errors.
- **Containment.** Preserve the last valid publication. Do not re-sign under another issuer or reset the counter.
- **Diagnostics.** Inspect the affected issuer, cRLSign usage, remaining issuer validity, current clock, reservation sequence and last revocation.
- **Authorized recovery.** Officer or administrator restores the correct binding, then invokes the authorized active CRL generation route or waits for the retiring-issuer scheduler.
- **Verification.** Verify DER signature, issuer, serial membership, freshness and an increasing issuer-local number from the public route.
- **Escalation and suspension.** Escalate before nextUpdate to PKI on-call. Pause affected issuance if timely status cannot be assured.

## Expired CRL · Critical

- **Detection.** CRL_STALE or nextUpdate at or before UTC now. CRL_EXPIRING is the advance warning.
- **Containment.** Withdraw stale distribution and notify relying parties of the affected scope.
- **Diagnostics.** Compare public and stored signed dates, clock synchronization, cache behavior and scheduler heartbeat.
- **Authorized recovery.** Authorized publisher issues a fresh full CRL using the same eligible generation. Clear managed stale caches.
- **Verification.** Fetch the original CDP path, verify signature and nextUpdate and check a known revoked leaf.
- **Escalation and suspension.** Escalate immediately to incident command. Suspend issuance on the affected generation until status obligations are met.

## OCSP responder unavailable · Critical

- **Detection.** OCSP_FAILURE or repeated tryLater for a known correct CertID.
- **Containment.** Preserve failure semantics. Prevent stale good responses. Keep independently verified CRLs available.
- **Diagnostics.** Check request format, issuer name and key hashes, digitalSignature, token, UTC, responder latency and database status.
- **Authorized recovery.** Restore the original authorized signer and route. Investigate unauthorized issuer requests separately.
- **Verification.** Run a fresh OpenSSL request against each affected issuer for a known good and revoked serial. Verify signatures and dates.
- **Escalation and suspension.** Contact PKI and network leads. Suspend issuance if mandatory online status cannot be provided.

## Issuing CA nearing expiration · Warning

- **Detection.** CA_EXPIRY or KEY_RETIREMENT within the configured warning period.
- **Containment.** Stop approving lifetimes that exceed the supported issuer horizon.
- **Diagnostics.** Compare both certificate and key dates, root validity, unexpired leaves and parent availability.
- **Authorized recovery.** CA administrator initiates a fresh CSR. Independent security officer verifies the offline ceremony and activates the successor.
- **Verification.** Verify old and new paths, CRLs, OCSP, predecessor state and absence of unexpected active generations.
- **Escalation and suspension.** Escalate scheduling risk to root custodians. Suspend if issuer validity, cryptoperiod or required status coverage lapses.

## Suspected CA key compromise · Critical

- **Detection.** Unexpected signing, missing custody evidence, unknown key access or unexplained journal divergence.
- **Containment.** Isolate affected nodes and preserve token and audit evidence. Officer declares compromise immediately.
- **Diagnostics.** Reconcile known leaves, approvals, token events, affected period and downstream caches.
- **Authorized recovery.** Invoke the Phase 6 compromise checklist. Request revocation at the offline parent. Replace through an independent ceremony.
- **Verification.** Confirm no affected issuance or status signatures, parent publication, fresh subscriber approvals and clean replacement paths.
- **Escalation and suspension.** Notify incident command, parent CA and relying parties. Never resume the suspect key.

## Backup overdue · Warning

- **Detection.** BACKUP_OVERDUE or age beyond policy, including no verified set.
- **Containment.** Protect the last known good archives, escrow and transaction logs.
- **Diagnostics.** Check actual snapshot start, scheduled task exit, fencing evidence, disk, permissions, custodian credentials and replication.
- **Authorized recovery.** Custodians arrange a fenced snapshot with new filenames and independently register the witness.
- **Verification.** Verify both encrypted archives, source inventory, age against policy and replicated custody evidence.
- **Escalation and suspension.** Escalate RPO breach to owner and officer. Suspend if signing or revocation history cannot be protected.

## Backup integrity failure · Critical

- **Detection.** BACKUP_INTEGRITY, unexpected digest, authentication failure or wrong key reference.
- **Containment.** Quarantine media and prevent release. Preserve the file and recorded hashes.
- **Diagnostics.** Check independent witness, key versions, archive pairing, transport and storage access history.
- **Authorized recovery.** Custodians verify a separately retained candidate. Recover only with authoritative later events accounted for.
- **Verification.** Perform isolated restoration, key challenges, signature and revocation checks. Record findings externally.
- **Escalation and suspension.** Escalate possible tampering to incident command. Suspend on loss of authoritative evidence or suspected key exposure.

## Audit integrity failure · Critical

- **Detection.** AUDIT_INTEGRITY, expired seal, broken MAC link or modified event prefix.
- **Containment.** Stop signing and preserve the database and external custody files read-only.
- **Diagnostics.** Check the pinned minimum sequence, deployment id, time, file ownership, key version and last independently witnessed position.
- **Authorized recovery.** Custodians restore verified originals. Only extend aged authentic evidence after incident review. Never initialize over a gap.
- **Verification.** Run independent verification, confirm expected position and review unsealed tail. Recheck guarded signing in isolation.
- **Escalation and suspension.** Notify independent auditor and security officer. No release while required proof fails.

## Suspected database rollback · Critical

- **Detection.** A current independent seal, issuance record, serial reservation or CRL number is ahead of the database.
- **Containment.** Fence all database writers, signers and publishers. Preserve both histories.
- **Diagnostics.** Compare trusted custody register, backup witness, binary logs, client evidence, maximum counters and journal reservations.
- **Authorized recovery.** DBA reconstructs authoritative state in isolation with officer supervision. If evidence is incomplete, require an incident decision and replacement plan.
- **Verification.** Verify every sealed prefix, journal, revocation and issuer sequence before a controlled canary.
- **Escalation and suspension.** Escalate to incident command immediately. Do not sign or publish from a rolled-back view.

## Signing journal inconsistency · Critical

- **Detection.** JOURNAL_BACKLOG persists after transactions settle or a stored artifact does not match its request.
- **Containment.** Freeze the affected queue. Do not discard reservations or submit duplicate requests.
- **Diagnostics.** Inspect request, issuer, signer logs, reserved serial, attempt and corresponding signed certificate.
- **Authorized recovery.** Officer and DBA use the existing verified reconciliation path for known signatures. Preserve unknown outcomes for investigation.
- **Verification.** Confirm exact request, public key, serial, issuer and signature match, single materialization and zero backlog.
- **Escalation and suspension.** Escalate to key custodians if signature outcome is unclear. Suspend for any risk of double signing.

## Failed recovery exercise · Critical

- **Detection.** Nonzero restore or release exit, restricted startup, invalid CRL or post-recovery canary failure.
- **Containment.** Keep the target offline. Prevent split-brain and preserve evidence from the failed stage.
- **Diagnostics.** Check schema and manifest versions, independent witness, signed prefix, keys, host configuration and clocks.
- **Authorized recovery.** Custodians retry only on a new clean target after identifying the cause. Keep production media untouched.
- **Verification.** Repeat the full drill and record elapsed time, verified signatures, canary, losses and approvals.
- **Escalation and suspension.** Notify continuity lead and officer. No target issuance until sign-off. Suspend the source if its integrity is also uncertain.
