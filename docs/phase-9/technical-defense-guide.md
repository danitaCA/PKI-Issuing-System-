# Technical defense guide

**Where is trust established?** The offline root signs a subordinate request. The ceremony verifies identity and the approved root fingerprint independently. The issuing service imports the chain and binds the issuer public key to the token key. The application does not need an online root signer. A lab root has no authority beyond its disposable clients.

**Why separate enrollment, approval and signing?** A valid CSR shows control of a key. A human reviewer establishes entitlement. The signer rechecks approval and policy rather than relying on the Vue screen. A valid token alone cannot establish that a particular subject name was authorized.

**Why keep a signing journal?** A database rollback cannot undo a token signature. The system persists intent and outcome around the external operation. A crash can leave uncertainty. Reconcile the journal and signed object before allowing another attempt. Do not trade evidence durability for a faster benchmark.

**How do rollover and revocation interact?** A successor takes new issuance. Previous certificates still need their original issuer identity and status history. Per-issuer CRLs preserve numbering. OCSP validates issuer identity and returns signed status. A missing authoritative answer must never be reported as GOOD. A compromised issuer cannot continue ordinary signing.

**What protects the evidence?** A local append history alone cannot establish that the database is current. An independent authenticated head and trusted sequence provide a comparison point. The recovery gate checks restored state before signing resumes. A party that controls both the database and all trusted witnesses defeats that independence.

**What did the drill establish?** The isolated process restored a test archive, refused inconsistent sequence state, reconciled and restarted. It produced a new CRL and a verifiable test leaf. This does not establish physical-device portability, an organizational recovery SLA or continuous availability.

**Why hold release?** Verification showed functional behavior. Supplier version matches require review, two scanner-critical Spring entries are unresolved, assurance of privileged identity and physical custody is incomplete, and independent testing remains outstanding.

## Local certificate verification

Anonymous POST /api/v1/validation/verify-cert accepts application/json with certificatePem, optional purpose and expectedDns, or application/pkix-cert with one DER leaf. Limits are 32 KiB JSON, 24,000 PEM characters and 16 KiB DER. Select TLS_SERVER (default), TLS_CLIENT, CODE_SIGNING or EMAIL. DNS checking requires an explicit exact ASCII DNS SAN for TLS_SERVER. An omitted expectedDns makes no hostname assertion.

CertificateValidationService checks dates, algorithms, leaf constraints, digital signature usage and EKU. It constructs a fixed Java PKIX path through a serving issuer to the pinned root. Trust and issuer material come from the service. No caller-selected trust or external revocation URL is needed. Synthetic bootstrap pins live in process memory. Configure the persistent root pin before restart.

The database must agree on serving issuer, serial, encoded leaf and revocation state. Accept only valid=true with result VALID and status GOOD. REVOKED is INVALID even with chainValidated=true. INDETERMINATE covers missing trust or unavailable status. Treat every error as a refusal. Inspect reason for policy failure. HTTP 400 covers malformed envelopes, 413 size violations and 429 throttling. Edge responses may omit JSON. The application limit is process-local. This endpoint checks local issuance only.
