# Security maintenance register

**All three release categories remain on HOLD.** Baseline 39d5152, evidence through 30 December 2026. This register consolidates [Phase 8 and 8.1 gates](phase-8/production-acceptance-matrix.md), [8.1 triage](phase-8/vulnerability-triage-report.md), [Phase 9 risks](phase-9/residual-risk-register.md) and [9.1 results](phase-9/phase-9.1-closure-report.md). Prioritize independent review of critical and high matches, trust and recovery controls. No accepted exceptions.

## How to read a record

D = isolated synthetic demonstration, I = restricted internal pilot, P = production. A listed tier requires a disposition. It does not establish exploitation. Severity for control gaps is an engineering priority. For non-package rows the installed baseline is the application 1.0.0-SNAPSHOT at 39d5152 or the explicitly missing infrastructure. Advisory is N/A for these controls. Every control row is **open** unless marked partial or deferred, both still outstanding. Owners are accountable roles pending individual assignment.

For a change record the revision, artifact digest, rationale, reviewer, sanitized evidence and date. Require separate CA policy and security approval for any exception with compensating controls and expiry. Reopen on changes of version, profile, topology or evidence. Never convert an unknown rating to low.

## Dependency records

The following family rules supply the owner, applicability, impact, action, verification, tiers and status for **every** component row. Scanner associations are candidates for review. No successful exploitation is established here.

- **M** · Backend security lead · D/I/P · Open. Maven tree and CycloneDX inventory matched OSV. Web handling, identity or service availability may be affected if the named feature is used. Trace each affected configuration and handler, obtain a supported aligned fix or independently reviewed non-applicability evidence, then repeat authorization, interoperability, full MySQL and SoftHSM tests, BOM and advisory scan. Keep the [individual Spring preconditions and vendor ratings](phase-9/vulnerability-remediation-register.md). The source search for XSLT, SSE and HTML binding features is insufficient to close S01–S03. Vendor ratings for 47884, 47890 and 59281 are medium, low and medium respectively.
- **N** · Frontend maintainer · D/I/P build chain · Open. npm audit and the lockfile show direct or inherited tooling exposure. Untrusted file or pattern processing may disrupt builds. Update the compatible parent and transitive tree on a supported runtime, review lockfile changes, run clean install, audit, typecheck, two isolated suites and production build. Do not infer browser exposure. Axios 1.23.0 cleared the prior high match. Node 24.11.1 reported engine warnings for nopt and abbrev. Recheck on compatible Node 24.15+.

### Maven matches

|ID|Resolved component|OSV advisory|Alias|Scanner rating|
|---|---|---|---|---|
|M-01|spring-web 6.2.19|[GHSA-53cv-4frm-9p27](https://osv.dev/vulnerability/GHSA-53cv-4frm-9p27)|CVE-2026-47889|HIGH|
|M-02|spring-web 6.2.19|[GHSA-549f-4rpc-3rw9](https://osv.dev/vulnerability/GHSA-549f-4rpc-3rw9)|CVE-2026-59281|MODERATE|
|M-03|spring-beans 6.2.19|[GHSA-96vf-qc2m-7q49](https://osv.dev/vulnerability/GHSA-96vf-qc2m-7q49)|CVE-2026-59282|HIGH|
|M-04|spring-webmvc 6.2.19|[GHSA-cqhh-73qg-8434](https://osv.dev/vulnerability/GHSA-cqhh-73qg-8434)|CVE-2026-59313|CRITICAL|
|M-05|jjwt-impl 0.12.6|[GHSA-j78m-9g88-c867](https://osv.dev/vulnerability/GHSA-j78m-9g88-c867)|CVE-2026-142242|HIGH|
|M-06|spring-webmvc 6.2.19|[GHSA-j9f9-w8pj-32f8](https://osv.dev/vulnerability/GHSA-j9f9-w8pj-32f8)|CVE-2026-47890|CRITICAL|
|M-07|spring-security-web 6.5.11|[GHSA-jvvm-h938-83p5](https://osv.dev/vulnerability/GHSA-jvvm-h938-83p5)|CVE-2026-59273|MODERATE|
|M-08|spring-webmvc 6.2.19|[GHSA-pc63-qcmh-9cmg](https://osv.dev/vulnerability/GHSA-pc63-qcmh-9cmg)|CVE-2026-47884|CRITICAL|
|M-09|spring-boot-autoconfigure 3.5.16, spring-boot-actuator-autoconfigure 3.5.16|[GHSA-qrf8-rpgm-gx6r](https://osv.dev/vulnerability/GHSA-qrf8-rpgm-gx6r)|CVE-2026-59414|CRITICAL|
|M-10|spring-security-web 6.5.11, spring-security-core 6.5.11|[GHSA-vj7f-9q44-g5xv](https://osv.dev/vulnerability/GHSA-vj7f-9q44-g5xv)|CVE-2026-59276|MODERATE|

### Maven applicability and retest focus

These are conditional impacts drawn from the saved OSV records linked above. Archive the evidence for each row even when a framework feature appears unused.

|ID|Potential impact and applicability question|Specific verification after maintenance|
|---|---|---|
|M-01|Cookie attributes could be lost on a reactive Jetty path. The observed server used embedded Tomcat.|Document deployed adapters and cookie policy. Verify response attributes.|
|M-02|Escaped binding errors may affect HTML rendering. The application uses JSON errors.|Review error rendering and check encoded field messages in the UI.|
|M-03|Data binding can consume excessive memory. Determine which endpoints bind collections.|Review binder configuration and verify bounded validation under normal workload.|
|M-04|Functional MVC event streams may lose message integrity. No direct SSE use identified.|Inventory functional routes and confirm returned media types.|
|M-05|Compressed encrypted token support could affect memory availability. JWT use alone does not prove this mode.|Document supported token formats and verify configured parser limits and session interoperability.|
|M-06|Fragment rendering may corrupt event streams. No direct rendering reference identified.|Verify active view resolvers and streaming handlers.|
|M-07|Expression-based matching may lead to unintended code execution if applicable.|Inventory matcher classes and confirm expression sources and authorization tests.|
|M-08|Inferred XSLT views could expose unintended resources. Source search found no XSLT view reference.|Verify runtime view resolution and supported return types.|
|M-09|Inconsistent path handling could undermine management authorization.|Review active Boot matchers against the route inventory and verify role enforcement at both ingress and application.|
|M-10|Sensitive value comparisons require framework review. No application-specific exposure established.|Check affected framework operations with vendor guidance and repeat authentication tests on the aligned version.|

### npm matches

|ID|Installed tooling|Direct or inherited advisory IDs|Immediate audit evidence|Severity|
|---|---|---|---|---|
|N-01|@vue/test-utils 2.6.0|GHSA-c859-jr93-m5j4, GHSA-g3hv-75wg-m249, GHSA-qxr8-q827-836c|js-beautify|moderate|
|N-02|editorconfig 3.0.2|GHSA-c859-jr93-m5j4, GHSA-g3hv-75wg-m249|minimatch|moderate|
|N-03|glob 13.0.7|GHSA-c859-jr93-m5j4, GHSA-g3hv-75wg-m249, GHSA-qxr8-q827-836c|direct, minimatch|moderate|
|N-04|js-beautify 2.0.3|GHSA-c859-jr93-m5j4, GHSA-g3hv-75wg-m249, GHSA-qxr8-q827-836c|editorconfig, glob|moderate|
|N-05|minimatch 10.2.6|GHSA-c859-jr93-m5j4, GHSA-g3hv-75wg-m249|direct, direct|moderate|

### Supplier records

The [supplier ledger](phase-9/supplier-records.csv) is a normative part of this register. Each current CSV row has ID **SUP-** followed by its one-based data row number at 39d5152 (exclude header). Preserve those IDs with this snapshot. Each carries digest, version, network, package, installed version, advisory, available severity, KEV alias, fix events, evidence URL and status. Apply these fields together with its row below. All current rows affect D/I/P and remain **open pending vendor and reachability review**.

|Image and version|Current records|Owner and potential impact|Required remediation and closure evidence|
|---|---:|---|---|
|MySQL 8.0.36|163|DBA · persistence integrity and availability|Confirm distribution backports, replace with supported digest, repeat migration, grants, backup and restore checks.|
|Prometheus v3.5.0|185|Monitoring lead · telemetry exposure or loss|Confirm compiled modules, restrict access, upgrade and verify scrapes, rules and alert routing.|
|Grafana 12.4.18|31|Platform lead · dashboard access and availability|Confirm Tempo pseudo-version ancestry for both high matches. Qualify vendor fix, repeat authenticated dashboard and populated failure-panel tests.|

Require refreshed OS and language inventories, vendor statements and digest-specific rescans for all three. The 335 Grafana 12.3.1 rows are historical. Its GO-2026-6888 alias matched the retained KEV snapshot. The pinned replacement includes Brotli 1.2.7 and the match disappeared. No blanket clearance follows. The other two inventories were carried forward. See [comparison and limitations](phase-9/supplier-vulnerability-disposition.md).

## Control and acceptance records

|ID and component|Priority and tiers|Applicability evidence and impact|Owner and action|Required evidence|
|---|---|---|---|---|
|SEC-01 independent assurance|High DIP|Internal regression leaves application and infrastructure exposure uncertain|Security authority commissions independent assessment and retest|Signed scope, findings, fixes and independent closure|
|IAM-01 privileged identities|High IP|Password and role checks lack verified MFA and operation binding. Stolen sessions could authorize privileged actions|IAM owner integrates provider, step-up, refresh and revocation enforcement|Provider binding, denial, replay protection and logout evidence per [MFA review](phase-8/mfa-security-verification.md)|
|IAM-02 role separation|High DIP|Separate accounts cannot establish distinct humans or every role combination|CA policy owner reviews entitlements, conflicting roles and operator duties|Signed role matrix and negative approval tests|
|VAL-01 validation and publication|High DIP · partial|Live local flow passed. Persistent trust, independent chains, policy combinations and historical issuer service remain incomplete|CA engineer verifies pin after restart, wrong chain, rollover and status freshness|Independent fixtures, client results and issuer-specific CRL and OCSP checks|
|REC-01 deployed backup alarm|High DIP · partial|Empty lab raised warning. Test schema verified age transitions only. Operators lack deployed confirmation|Continuity lead runs authorized encrypted backup, verification and aging drill in one isolated deployment|Source timestamp, open/resolved/reopened samples and restored DB, journal, statuses, CRLs and audit reconciliation|
|REC-02 recovery custody|High IP|Local keys and media cannot demonstrate independent retention or rollback resistance|Independent custodians separate keys, lock retention and replicate offsite|Deletion controls, expiry evidence and witnessed restore|
|AUD-01 audit trail|High IP|Local seals cannot establish immutable off-host custody, per-event guarantees or export completeness|Audit custodian operates separate append-only checkpoint service|External heads, gap and rollback detection, retention and export verification|
|KEY-01 hardware|High IP|SoftHSM lacks production assurance. Key loss or exposure could invalidate trust|HSM owner qualifies device, firmware, mode, certification and HA|Module documents, non-exportability, contention, failover and key identity reports|
|KEY-02 ceremonies|High IP|Synthetic root and file-based recovery cannot qualify vendor restore|CA custodians witness offline root, quorum recovery, compromise and rollover|Approved records, device restore and independent post-cutover validation|
|NET-01 network and secrets|High IP|Loopback TLS cannot prove external isolation or management safety|Network owner verifies segmentation, ingress, egress, operator access, provisioning and rotation|Topology, TLS and rotation tests including stable DNS, AIA, CDP and OCSP from external clients|
|OPS-01 operational response|High IP|Local monitoring leaves delivery and staffing unproven|Operations lead exercises escalation, rollback, incident response and duty cover|Named rota, delivery receipts, incident and rollback timings|
|OPS-02 monitoring UI|Medium DIP · partial|Failure counter absent during rehearsal. Populated chart unverified|Monitoring lead verifies both empty and populated series|Scrape data and screenshots for both states|
|REL-01 reliability|Medium DIP · partial|Worker timeout, forced fork exit and failed recovery attempts in [history](phase-9/test-reliability-report.md) reduce reproducibility|Test owner repeats isolated builds and diagnoses recurrence|Consecutive clean runs with exit, resources, timing and skip records|
|REL-02 CI and provenance|High IP|Remote protected build, Windows recovery gate, license clearance and signed provenance unverified|Release engineer verifies branch rules, dependencies, builder trust and licenses|Remote green revision, Windows drill, signed BOM and digest attestations|
|PERF-01 issuance|High IP|Short bursts cannot prove 10/s development or 50/s production. Backlogs possible|SRE measures sustained realistic approvals, HSM concurrency and database durability|Long-run rates, failures and queue depth at both targets|
|PERF-02 status|High IP|OCSP below 500/s and p95/p99 25/50 ms objectives. CRL at 100k unverified|SRE measures concurrent status and publication on representative data|Latency distribution, stale checks and 100k-entry CRL within 10 s|
|PERF-03 interactive load|Medium IP|Validation, CRUD and parsing load unproven. Requests may time out|Performance lead runs realistic client workload|Validation p95/p99 50/100 ms at 100 clients, CRUD p95 100 ms at 50 clients and CSR parse p95 20 ms or better|
|DR-01 continuity|High IP|Single-host timings cannot establish uptime or recovery objectives|SRE and recovery owner exercise redundant infrastructure and full outage|99.9% business-hours availability, RPO ≤1 h and RTO ≤4 h with independent reconciliation|

## Requirement-level maintenance

The [requirement ledger](phase-9/requirements-traceability-matrix.md) is incorporated by ID as **REQ-&lt;original ID&gt;**. Retain every partial, failed, deferred or unverified row with its component, evidence pointer, limitation, status and release scope. These include export formats, enrollment and approval combinations, profile and SAN policy, administration, protocol coverage, credential policy, notification delivery, database capacity and test coverage. Existing deferrals for directory integration, SIEM streaming and timestamping remain visible. No new deferrals.

For each such row use the same baseline and no advisory. The responsible subsystem maintainer and product owner must reconcile the original [SRS](phase-1/02-srs.md) clause, implement missing applicable behavior within the freeze and supply a mapped test, observed output and acceptance signature. Treat trust, authorization and integrity gaps as high priority due to possible incorrect issuance or status. Other functional gaps are medium priority due to incomplete workflows. Apply stricter control rows above where relevant. Historical FR-051 wording about an absent controller is superseded by the implemented validation route. Full revocation coverage stays partial.
