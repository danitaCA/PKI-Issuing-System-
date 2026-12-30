# Release gates · Phase 9.1

|Gate|Restricted demonstration|Internal pilot|Production|
|---|---|---|---|
|Trust and identities|Disposable SoftHSM and synthetic names only|Separate test hierarchy and approved operators|Qualified HSM, independent custodians and approved trust distribution|
|Functional flow|HTTPS issuance to revocation passed. Offline ceremony and recovery tested separately.|Also require repeatable deployment and rollback|Also require production topology and migration rehearsal|
|FR-050|Local issuer workflow passed. Independent chain cases remain open.|Require supported profile matrix and restart tests|Require independent interoperability and policy approval|
|Supply chain|Hold for outstanding supplier and framework review|Require reviewed immutable inventory|Require continuous scanning, signed provenance and response SLA|
|Security coverage|Targeted verification incomplete|Require independent assessment and retest|Require independent sign-off and formal risk acceptance|
|Capacity|One operator, one request at a time, no SLA|Require bounded load and failure envelope|Original capacity, availability and recovery objectives remain binding|
|Backup|Require successful isolated verification and alert lifecycle|Also require scheduled restores|Also require independent storage, custody and DR proof|
|Decision|HOLD|HOLD|HOLD|

Read with the [requirement register](requirements-traceability-matrix.md). In-scope functional requirements carry forward across all tiers. A partial or failed control has no implied acceptance. A laboratory substitute only applies to a synthetic demonstration. No new exclusions or changes to the SRS.
