# Residual risk and ownership

No risk acceptance has been granted. Each owner must record scope, evidence, decision maker, review date and expiry. Exceptions require CA policy and security approval. Confirmed applicable unresolved critical findings preclude release.

|Risk|Accountable function|Required evidence|
|---|---|---|
|S01–S03 server framework|Platform engineering|Qualified aligned fix, repeated SBOM and independent reachability review|
|D01 image dependencies and licenses|Supply chain owner|Supported immutable images, vendor dispositions, signed provenance, license clearance|
|D02 build tooling|Frontend lead|Patched tree, isolated CI and repeat audit|
|I01 privileged identity|Identity owner|Provider binding, step-up, denial and revocation tests|
|B01 recovery gap|Continuity and independent custodians|Verified backups, retention and complete timed restore|
|R01 limited assurance|Security authority|Independent written scope, results and retest|
|F01 missing validation API|Product owner|Disposition against FR-050 and acceptance evidence|
|P01 service objectives|SRE|Production-like long-run load, HA, failure and latency evidence|
|Root, token and checkpoint independence|CA policy authority|Witnessed ceremonies, certified device evidence and protected external sequence|
|External publication and operator readiness|Operations|Independent relying-party tests, incident drills and staffing records|

## Phase 9.1 additions

The platform owner must resolve the Grafana KEV component match before distribution. The CA owner must verify persistent trust configuration and issuer rollover with FR-050. The test owner must reproduce reliable worker shutdown. No risk acceptance recorded.
