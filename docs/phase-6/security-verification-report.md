# Phase 6 security verification

## Authorization and lifecycle

The authority controller uses the authenticated principal. Method security limits ceremony creation and import to CA administrators, activation and containment to security officers, and inspection to those roles and auditors. Mutations exclude combined auditor roles. The database checks both the initiating and importing ids against the approving principal, even for dual-role accounts. The fingerprint input binds approval to the staged certificate. HTTP denials are logged and written to audit_events where the database is available. Validation conflicts are distinct from access denials. Preserve gateway logs and the independent incident register.

| Risk | Executable coverage |
| --- | --- |
| Two pending ceremonies or simultaneous cutovers | RolloverRecoveryTest races two requests for each generation and expects one success and one conflict per race. |
| Self-approval and role escalation | Dual admin/officer requester and end entity both receive 403. A separate officer succeeds. |
| Untrusted anchor, mismatched public key and invalid constraints | RootCaIsolationSecurityTest exercises import policy. The former immediate activation path was removed. |
| Premature retirement, issuer substitution, historical mix-ups | Reject retirement with valid leaves. Verify both chains, signatures, legacy routing, cross-issuer CRL absence and OCSP against actual endpoints. |
| Unknown or malformed OCSP, signing outage, stale publication, rollback | StatusServiceTest and the original LiveInteropTest exercise protocol handling, signature verification and monotonicity. |
| Compromised issuer | The recovery drill declares compromise only on the restored instance. Active lookup, status generation and current CRL retrieval must fail. |
| Stale or forged restore | The drill supplies an inconsistent witness and changes encrypted bytes. RecoveryGate refuses restricted data before release. |
| UI authorization | authority.spec.ts tests combined auditor permission, different fingerprints and cancellation. API authorization remains authoritative. |

## Additional checks

AuthorityEligibilityTest passed five cases covering stale ACTIVE entities after state changes, request and recovery barriers, issuance cryptoperiod expiry, a concurrent retirement lock and missing or occupied token references. The lock test uses H2. The separate rollover races use real MySQL and SoftHSM. An incorrect decryption key, modified ciphertext, inconsistent checkpoint and rolled-back CRL sequence all prevented release in the live drill. Pending CSR export matched byte for byte across a process restart. A direct PowerShell invocation without release approval failed before opening a database or token.

## Residual risks

- SoftHSM tests demonstrate the configured PKCS#11 behavior. The inventory's non-exportability status reflects the generation template and an opaque Java key handle. It does not independently attest device attributes, certification or tamper resistance.
- Availability is sampled. OCSP eligibility is a local check, not a guarantee of externally reachable service. Probe signed responses over the deployed origin and monitor every retiring generation.
- The database and HSM do not form one distributed transaction. A crash may leave an orphan key or a durable signing reservation. Reconcile orphaned objects and journals under dual control. Never automatically retry an uncertain signature.
- A current external witness and independent approval are operational trust inputs. A database administrator can bypass application controls. This implementation supplies neither a production WORM service nor continuous replication. Keep signing nodes fenced until authoritative state is established.
- This drill does not prove full datacenter failover, physical device-loss recovery, long retention, customer-scale throughput, real-world incident authorization or production RPO/RTO. Test these separately. No FIPS or device certification claims.
