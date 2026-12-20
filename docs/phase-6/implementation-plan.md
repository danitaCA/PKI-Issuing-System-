# Phase 6 implementation plan

20 December 2026. Scope follows the supplied key lifecycle and DR brief, which supersedes the original Phase 1 roadmap ordering. No Phase 7 features.

## Inspection

The repository started clean on main at e3fb08a. Reviewed the 218 tracked files by inventory and traced the authority, signer and publication paths against the Phase 1 architecture, RBAC and recovery objectives and the Phase 3–5.1 reports. Phase 2 has no separate report. Source findings govern implementation.

* V1–V3 define users, profiles, approvals and enrollment. V4 has immutable foreign keys from certificates and attempts to the CA and globally unique certificate serials. Keep those global constraints and lookup URLs. V5 and V6 store revocations, per-issuer CRLs and renewal relationships. V7 independently reserves each signing request, issuer and serial. Never edit those migrations.
* CaAuthorityService selects the first ACTIVE CA and currently activates on import. CaBootstrapRunner must not create a replacement after a compromise. The adapter checks key correspondence but unbound aliases are process-local until certificate binding. Preserve the existing HSM-only path for live operations.
* CaIssuanceService obtains one active signer before signing or reconciling. Lock the exact eligible generation until commit. Preserve journal identity and block ambiguous recovery. CertificateQueryService already downloads against the stored CA. CertificateBuilderService needs scoped endpoints. Legacy discovery paths must stay with the original issuer.
* StatusService currently uses the active CA for CRL creation, download, history, availability and OCSP. CrlPublication checks only one issuer. Maintain explicit scopes for historical CRLs, match OCSP CertID against the correct issuer and fail closed on ambiguity. Do not use compromised keys.
* SecurityConfig, method guards, the existing role model, lifecycle audit table, transaction manager and UTC clock remain in use. The existing CA tab assumes one authority.

## Implementation order

1. V8 adds lifecycle metadata, a serialization row, predecessor and approval data, incidents and recovery control. Use an independent security officer for activation and immediate containment for compromise. Preserve original public material.
2. Refactor signing, status and legacy discovery bindings. Add constrained lifecycle APIs and Vue administration. Exercise transition, role, replay and isolation tests.
3. Add offline authenticated backup with an external latest checkpoint, separate test token protection, restricted restore and validation. Keep the original instance untouched in disaster exercises. Require evidence of authoritative state before release.
4. Exercise a separate root ceremony, two live token keys, two generations, scoped OCSP and CRLs, restart, isolated restore and negative cases. Run the full MySQL, SoftHSM, Maven, OpenSSL, Vitest, TypeScript, Vite and whitespace gates. Report measurements separately from proposed one-hour RPO and four-hour RTO.

## Fresh baseline

Before implementation, ran backend/verify-mysql.ps1 using Java 21. Maven package took 04:05 with 127 passed, zero errors, failures or skips including real MySQL, live SoftHSM and OpenSSL. Baseline log copied to backend/target/phase6-baseline.log. In frontend, npm.cmd run test:unit passed 25 in five files, vue-tsc.cmd --noEmit succeeded and npm.cmd run build transformed 135 modules in 7.91 seconds.
