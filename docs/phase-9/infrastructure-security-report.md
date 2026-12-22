# Deployment and supply chain · December 22, 2026

## Local linux/amd64 inventory

|Image|SHA-256 identity|SBOM rows / rows with license metadata|Unique queried coordinates / matched coordinates / distinct OSV IDs|
|---|---|---:|---:|
|mysql:8.0.36|a532724022429812ec797c285c1b540a644c15e248579c6bfdf12a8fbaab4964|144 / 138|19 / 8 / 163|
|prom/prometheus:v3.5.0|63805ebb8d2b3920190daf1cb14a60871b16fd38bed42b857a3182bc621f4996|421 / 0|217 / 20 / 168|
|grafana/grafana:12.3.1|2175aaa91c96733d86d31cf270d5310b278654b03f5718c59de12a865380a31f|607 / 32|568 / 43 / 308|
|pki8verify-app lab|9fae04de40aafff1b14462daa6e4576173289277fc97751f768a059847a5175e|Separate Maven BOM|See verification report|
|pki8verify-proxy|6e131d66e893153ab3a772921ef081fdf98d62bcbf630a6866d113b41ae16aa7|Static Vue and Alpine inventory|See verification report|

Trivy 0.69.3 generated offline CycloneDX files in backend/target at 17:22:53, 17:23:54 and 17:26:32 UTC respectively. CycloneDX generation alone performs no vulnerability assessment. For reproduction, export one immutable image at a time with docker save. Use trivy image --offline-scan --format cyclonedx --input on each archive. Name reports mysql-9.json, prometheus-9.json and grafana-9.json in backend/target. Run python deploy/supplier-inventory.py from the root. Public OSV batch queries used versioned Go, PyPI, npm and Grafana Alpine 3.23 package URLs. No continuation tokens returned. 428 distinct IDs across images, not additive. Multiple aliases and repeated embedded components may overlap. This is a review queue. Severity, code use and distribution backports remain unresolved.

122 Oracle Linux RPM records, unversioned components and unmapped names remain outside this method. Binary-to-source Alpine mappings and included runtime libraries can be incomplete. OSV and npm did not provide database snapshot timestamps. No local Trivy vulnerability DB freshness claim. Require independent current vendor scans before acceptance. Supplier tags, firmware, Docker host, JDK, CI actions and monitoring plugin support lifetimes are not qualified here. License fields do not establish rights. Trivy reported SPDX normalization warnings. Require legal review of exact redistribution terms including missing and embedded dependencies.

The Maven BOM lists 97 components and npm lists 158 with license metadata in the reviewed inventories. Node tooling runs at build time. Only dist is copied into the edge image. The lab adds SoftHSM to the runtime. Signed Alpine packages, pinned base digests and update checksums constrain inputs. Mutable supplier tags, toolchains, build timestamps and external repositories prevent a bit-for-bit reproducibility claim. Verify signed release provenance independently.

## Boundaries

Compose specifies non-root app 10001, proxy 101, lab DB 999, Prometheus nobody and Grafana 472. Read-only roots, dropped capabilities, no-new-privileges, tmpfs and CPU/memory limits reduce exposure. Networks separate data, edge, scraping and dashboards. External files provide secrets. The local proxy uses TLS 1.2/1.3, 10 s header/body, 3 s connect and 30 s upstream read timeouts. Per-client login and public limits are 2/s and 50/s with separate bursts. These do not establish distributed abuse resistance. Production overlays require separate host, trust, forwarding, external publication and PKCS#11 provider verification.

## Recovery and backup alarm

Operations.backupAge uses the latest start time of a VERIFIED record with verification at or after start and no later than current UTC. No eligible row yields -1. A negative age or age at least the configured limit (default 24 h) raises BACKUP_OVERDUE. This is distinct from invalid or failed backup status. A new tmpfs DB starts without prior inventory. There is no autonomous custody job in the lab. Preserve the warning. A 24-hour warning threshold alone cannot enforce an hourly RPO.

The [custody procedure](../phase-7/backup-governance.md) requires independently fenced writers and token sessions. The drill checked a wrong key, altered authenticated archive, stale witness, release gate and inconsistent sequence. It restored the isolated schema and test token, confirmed RESTORED status and a VERIFIED exercise, restarted, generated CRL 2 and verified a new test certificate. The measured interval includes a deliberate failed release and restart checks. The drill is separate from the new Compose database and cannot satisfy its backup alarm. External scheduling, retention, operator approval, offline key custody and actual lost transactions remain unverified.
