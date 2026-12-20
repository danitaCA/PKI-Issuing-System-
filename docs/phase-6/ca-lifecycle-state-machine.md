# Issuing authority state machine

A CA id identifies a single generation. The certificate, original CSR, chain and token reference remain attached to that generation. The predecessor identifies the previous generation under the same parent, never an additional certificate in the PKIX path. V8 preserves the global leaf serial index and original lookup APIs. It pins legacy discovery to the previously active id. Multiple active rows block migration at the unique generated index. Resolve inconsistent histories offline before migration.

| From | To | Who and prerequisites |
| --- | --- | --- |
| No pending ceremony | INITIALIZING → PENDING_ROOT_SIGNATURE | CA admin, configured root pin, live PKCS#11, approved key and unique name. The first state is internal to the transaction. |
| PENDING_ROOT_SIGNATURE | PENDING_ACTIVATION | CA admin imports matching public certificate and parent. No leaf signing rights. |
| PENDING_ACTIVATION | ACTIVE | Security officer distinct from requester and importer checks the exact SHA-256 fingerprint. Validate path, deadline, predecessor and key again. |
| ACTIVE | RETIRING | Same activation transaction. Historical status signing only. |
| RETIRING | RETIRED | Officer after all leaves and published CRLs expire. Keep public evidence. |
| Pending or INITIALIZING | DECOMMISSIONED | Admin abandons without deleting token objects. |
| ACTIVE, RETIRING, SUSPENDED, PENDING_ACTIVATION or RETIRED | COMPROMISED | Officer records incident. Block signing permanently. |

SUSPENDED is retained for compatibility and cannot sign or reactivate. No generic state setter, key destruction or automatic reactivation exists. Auditors cannot mutate even with a second role. The test bootstrap is a separate development-only path. Disable it in operated environments.

The control row serializes ceremonies. The unique active index enforces at most one issuer even if the application makes a mistake. Issuance, revocation and online signing lock their exact issuer row. A transaction already holding the lock may finish before containment commits. A waiting signer must recheck status. Ambiguous signing journal entries require manual reconciliation. PKCS#11 objects do not participate in MySQL rollback. Quarantine orphan objects after interrupted generation and never reuse their identifiers.

Certificate expiry, the issuance cryptoperiod, retirement and destruction are independent. The default issuance deadline is 1,825 days from creation. Plan replacement at least 90 days early. Retain authorized historical validation through the final leaf and CRL lifetime and any longer contractual obligation. Extend retention operationally before approving retirement. Retain historical public material per evidence policy.
