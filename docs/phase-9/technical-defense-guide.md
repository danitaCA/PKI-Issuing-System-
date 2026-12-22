# Technical defense guide

**Where is trust established?** The offline root signs a subordinate request. The ceremony verifies identity and the approved root fingerprint independently. The issuing service imports the chain and binds the issuer public key to the token key. The application does not need an online root signer. A lab root has no authority beyond its disposable clients.

**Why separate enrollment, approval and signing?** A valid CSR shows control of a key. A human reviewer establishes entitlement. The signer rechecks approval and policy rather than relying on the Vue screen. A valid token alone cannot establish that a particular subject name was authorized.

**Why keep a signing journal?** A database rollback cannot undo a token signature. The system persists intent and outcome around the external operation. A crash can leave uncertainty. Reconcile the journal and signed object before allowing another attempt. Do not trade evidence durability for a faster benchmark.

**How do rollover and revocation interact?** A successor takes new issuance. Previous certificates still need their original issuer identity and status history. Per-issuer CRLs preserve numbering. OCSP validates issuer identity and returns signed status. A missing authoritative answer must never be reported as GOOD. A compromised issuer cannot continue ordinary signing.

**What protects the evidence?** A local append history alone cannot establish that the database is current. An independent authenticated head and trusted sequence provide a comparison point. The recovery gate checks restored state before signing resumes. A party that controls both the database and all trusted witnesses defeats that independence.

**What did the drill establish?** The isolated process restored a test archive, refused inconsistent sequence state, reconciled and restarted. It produced a new CRL and a verifiable test leaf. This does not establish physical-device portability, an organizational recovery SLA or continuous availability.

**Why hold release?** Verification showed functional behavior. Supplier version matches require review, two scanner-critical Spring entries are unresolved, assurance of privileged identity and physical custody is incomplete, and independent testing remains outstanding.
