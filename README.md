# PKI Issuing Certificate Authority System

**Engineering handover · Feature freeze · HOLD for demonstration, pilot and production**

Start with [current project status](docs/PROJECT_STATUS.md), [technical handover](docs/TECHNICAL_HANDOVER.md), [developer mastery guide](docs/DEVELOPER_MASTERY_GUIDE.md) and [security maintenance register](docs/SECURITY_MAINTENANCE_REGISTER.md). These documents supersede historical release statements and examples below. Use only isolated synthetic environments. Never reuse sample credentials.

## Phase 9 release hold

Read the [security assessment](docs/phase-9/final-security-assessment.md), [release decisions](docs/phase-9/release-acceptance-decision.md) and [private disclosure instructions](SECURITY.md). Installation is limited to [isolated engineering verification](docs/phase-9/demonstration-runbook.md). No demonstration distribution, pilot or production deployment is approved.


## Phase 8.1 release assessment

Release is on hold. See the [remediation report](docs/phase-8/phase-8.1-remediation-report.md) and [production acceptance matrix](docs/phase-8/production-acceptance-matrix.md). Before building either Linux amd64 image, run `./deploy/fetch-updates.ps1` to populate the ignored APK directories. The [runbook](docs/phase-8/deployment-runbook.md) covers the additional lab dependencies.

For an isolated Windows workload use `./backend/benchmark.ps1 -SustainSeconds 30 -Profile -Scale` in a fresh shell with test prerequisites installed. This creates disposable MySQL data and SoftHSM keys. Remove the reported test directories after shutdown. The scale option adds real test issuance and transaction-local synthetic CRL fixtures. Never use production token paths or production credentials.

## Phase 8 verification

See the [implementation report](docs/phase-8/implementation-report.md), [measured workload](docs/phase-8/performance-benchmark-report.md), [NFR matrix](docs/phase-8/non-functional-requirements-verification.md), [deployment and rollback runbook](docs/phase-8/deployment-runbook.md) and [release gates](docs/phase-8/production-security-checklist.md). Run the local workload separately with `powershell.exe -NoProfile -File backend/benchmark.ps1`. It creates a private SoftHSM token and a disposable MySQL instance. Never load test an existing CA.

Use deploy/compose.yml with exactly one of lab.yml or production.yml as described in the runbook. Lab data and token state are ephemeral. The development-only root Compose database now requires DB_ROOT_PASSWORD and DB_PASSWORD, and binds only to loopback. Keep secrets outside the checkout. Use Node 24.15+ for the updated frontend tooling. The production UI omits the evaluation switcher. Production acceptance remains open.

## Phase 7 · Operations and security

Read the [implementation report](docs/phase-7/implementation-report.md), [monitoring configuration](docs/phase-7/monitoring-architecture.md), [metrics](docs/phase-7/metrics-reference.md), [alert policy](docs/phase-7/alerting-policy.md) and [incident runbooks](docs/phase-7/operational-runbooks.md). V9 adds session invalidation, operational records and an audit consistency floor. Existing JWTs require a new login. Back up and verify V8 before migration. The [independent seal ceremony](docs/phase-7/audit-checkpoint-architecture.md) and [V9 archive requirements](docs/phase-7/backup-governance.md) supersede the earlier backup CLI instructions.

After sign-in, CA administrators, security officers and auditors can view operations on the dashboard. Only eligible administrators and officers can acknowledge alerts. Liveness and readiness are available at /actuator/health/liveness and /actuator/health/readiness. Do not restart the application solely on readiness failure. Other Actuator paths are denied.

Use the existing Windows verification script on an isolated host. See the [failure exercise](docs/phase-7/operational-failure-exercise.md) and [security verification](docs/phase-7/security-verification-report.md) for coverage. Local Prometheus and Grafana are optional Compose profiles. Independent audit custody, secure secret provisioning, host monitoring and storage retention require separate operational setup.

## Phase 6 · Issuer lifecycle and controlled recovery

Start with the [implementation report](docs/phase-6/implementation-report.md), [state machine](docs/phase-6/ca-lifecycle-state-machine.md), [rollover ceremony](docs/phase-6/ca-rollover-ceremony.md) and [compromise checklist](docs/phase-6/ca-compromise-response.md). These supersede earlier single-issuer instructions. Back up before V8. Disable automatic bootstrap, configure the independent root SHA-256 fingerprint and preserve the original HTTPS publication origin.

Use **Certificates → CA enclave** to inspect generations, initiate a CSR, stage a signed issuer and obtain independent officer approval. Import alone cannot activate a CA. Keep historical keys available for authorized status signing.

Run `.\backend\verify-mysql.ps1` on the isolated Windows test host described below. The rollover exercise also requires the SoftHSM2 utility at C:/SoftHSM2/bin and the x64 library under C:/SoftHSM2/lib. It uses disposable token storage, separate MySQL schemas and an offline test signing process. For frontend checks run `npm run test:unit`, `npx vue-tsc --noEmit` and `npm run build` in frontend.

Review the [backup design](docs/phase-6/backup-and-recovery-architecture.md) and [recovery runbook](docs/phase-6/disaster-recovery-runbook.md) before using the offline development recovery utility. Its release decision depends on an independently authenticated current checkpoint. Physical HSM recovery and production recovery objectives require separate validation.

[![Phase 1 Status](https://img.shields.io/badge/Phase%201-Design%20Complete-success)](docs/phase-1/01-project-charter.md)
[![Phase 2 Status](https://img.shields.io/badge/Phase%202-Auth%20%26%20RBAC%20Complete-success)](README.md#6-phase-2-quick-start--verification-guide)
[![Phase 3 Status](https://img.shields.io/badge/Phase%203-RA%20Workflow%20%26%20CSR%20PoP%20Complete-success)](docs/phase-3/implementation-report.md)
[![Phase 4 Status](https://img.shields.io/badge/Phase%204-CA%20Signing%20%26%20SoftHSM%20Complete-success)](docs/phase-4/implementation-report.md)
[![Backend](https://img.shields.io/badge/Backend-Java%2021%20%7C%20Spring%20Boot%203.3.4-orange)](backend/pom.xml)
[![Frontend](https://img.shields.io/badge/Frontend-Vue%203%20%7C%20TypeScript%20%7C%20Vite-green)](frontend/package.json)
[![Tests](https://img.shields.io/badge/Automated%20Tests-100%20Passed-brightgreen)](README.md)
[![Database](https://img.shields.io/badge/Database-MySQL%208.0%20%7C%20Flyway-blue)](docs/phase-1/06-data-model.md)
[![Crypto](https://img.shields.io/badge/HSM-PKCS%2311%20%7C%20SoftHSM2-red)](docs/phase-1/09-threat-model-and-security-requirements.md)

---

## 1. Executive Summary & Project Purpose

The **PKI Issuing Certificate Authority System** is an enterprise-grade, web-based cryptographic service designed to issue, manage, validate, and revoke standard X.509 v3 digital certificates. Operating as a Subordinate (Issuing) CA within a formal Public Key Infrastructure hierarchy, the system enforces:

- **Hardware-Protected Private Keys:** The CA private signing key is generated inside a PKCS#11 cryptographic token boundary (SoftHSM2 for development/testing, physical HSM for production) and is **strictly non-exportable** (`CKA_EXTRACTABLE=false`). At no point does the CA private key exist in plaintext in database records, logs, or application memory.
- **Client Key Sovereignty:** End Entity private keys are generated strictly on the client device and are **never** transmitted to the CA. Only PKCS#10 Certificate Signing Requests (CSRs) with proof-of-possession signatures are processed.
- **Enforced Separation of Duties:** Strict Role-Based Access Control (RBAC) across five primary roles (`CA_ADMIN`, `RA_OPERATOR`, `SECURITY_OFFICER`, `AUDITOR`, `END_ENTITY`), preventing self-approval and unilateral rogue certificate issuance.
- **Protocol scope.** X.509 issuance, PKCS#10 and a controlled OCSP POST profile. See the Phase 5.1 verification record for coverage and limitations.
- **Tamper-Evident Auditing:** Every security-relevant event is recorded in an immutable, append-only audit trail chained via `HMAC-SHA256` signatures.

---

## 2. Technology Stack

| Domain | Technology | Version | Rationale & Architectural Role |
| :--- | :--- | :--- | :--- |
| **Backend Runtime** | Java OpenJDK | 21 LTS | Enterprise stability, Virtual Threads, modern language features. |
| **Backend Framework** | Spring Boot | 3.3.x | Spring Web, Spring Security 6, Spring Data JPA, Actuator. |
| **Frontend Framework** | Vue 3 + TypeScript | 3.4+ / TS 5.x | Reactive UI, strict typing, maintainable component design. |
| **Frontend Tooling** | Vite | 5.x | Instant development HMR, optimized ESM bundling. |
| **State Management** | Pinia | 2.x | Lightweight, type-safe authentication and session state. |
| **Database** | MySQL Server | 8.0 / 8.4 LTS | ACID transactions, B-Tree serial indexing, InnoDB engine. |
| **Database Migrations**| Flyway | 10.x | Version-controlled, reproducible SQL schema migrations. |
| **Cryptographic Library**| Bouncy Castle | 1.78+ (`bcpkix-jdk18on`) | ASN.1 codec, PKCS#10 CSR parsing, X.509 v3 builders. |
| **Development HSM** | SoftHSM2 via SunPKCS11 | v2.6.x | PKCS#11 v2.40 standard token emulator for Dev and CI. |
| **Testing** | JUnit 5, Mockito, Vitest, Playwright | Latest LTS | Comprehensive test pyramid across unit, security, integration, and E2E. |
| **Containerization** | Docker & Docker Compose | Compose v2 | Reproducible multi-container stack (App, DB, SoftHSM fixture). |

---

## 3. Five Primary Stakeholder Roles

```mermaid
graph LR
    Admin["CA Administrator<br/>(ROLE_CA_ADMIN)"]
    RA["RA Operator<br/>(ROLE_RA_OPERATOR)"]
    Sec["Security Officer<br/>(ROLE_SECURITY_OFFICER)"]
    Aud["Auditor<br/>(ROLE_AUDITOR)"]
    EE["End Entity<br/>(ROLE_END_ENTITY)"]

    Admin -->|"CA Config & Profiles"| CA["Issuing CA Engine"]
    RA -->|"Reviews CSRs & Approves"| CA
    Sec -->|"Monitors Keys & Incidents"| CA
    Aud -->|"Read-Only Compliance"| CA
    EE -->|"Submits CSRs & Downloads Certs"| CA
```

1. **CA Administrator (`ROLE_CA_ADMIN`):** Configures CA operating parameters, certificate profiles, system settings, and user accounts.
2. **RA Operator (`ROLE_RA_OPERATOR`):** Inspects applicant identities, validates CSR attributes, and formally approves or rejects enrollment requests (self-approval prohibited).
3. **Security Officer (`ROLE_SECURITY_OFFICER`):** Oversees cryptographic key lifecycle, monitors high-priority security audit events, and authorizes emergency revocations.
4. **Auditor (`ROLE_AUDITOR`):** Strictly read-only access to audit logs, issuance history, revocation records, and cryptographic hash-chain verification.
5. **End Entity (`ROLE_END_ENTITY`):** Submits client-generated CSRs, tracks approval status, downloads issued certificates and chains, and requests revocation for owned certificates.

---

## 4. Repository Structure & Phase Organization

```
.
├── README.md                                    # Root Project Overview & Orientation
├── docs/
│   └── phase-1/                                 # Phase 1: Complete System Blueprint & Design Baseline
│       ├── 01-project-charter.md                # Mission, objectives, scope, and governance
│       ├── 02-srs.md                            # Complete Software Requirements Specification
│       ├── 03-assumptions-and-open-questions.md # Technical assumptions, trade-offs, and open items
│       ├── 04-stakeholders-and-rbac.md          # 5-role taxonomy, SoD rules, and endpoint permissions
│       ├── 05-system-architecture.md            # Modular monolith, layer design, and HSM adapter
│       ├── 06-data-model.md                     # Normalized MySQL schema, data dictionary, ERD
│       ├── 07-api-contracts.md                  # REST OpenAPI specifications and protocol contracts
│       ├── 08-workflows-and-state-machines.md   # 12 operational workflows and finite state machines
│       ├── 09-threat-model-and-security-requirements.md # STRIDE analysis, PKI mitigations, key rules
│       ├── 10-nonfunctional-requirements.md     # Measurable performance, availability, and RTO/RPO
│       ├── 11-acceptance-criteria-and-test-strategy.md # Traceable ACs and multi-tier test pyramid
│       ├── 12-development-roadmap.md            # 10-phase roadmap with explicit MVP boundaries
│       ├── 13-requirements-traceability-matrix.md # Full RTM mapping requirements to tests & phases
│       ├── 14-decisions-and-risks.md            # Architecture Decision Records (ADRs) & Risk Register
│       └── diagrams/                            # Raw Mermaid diagram sources
│           ├── system-architecture.mmd          # Modular monolith component architecture
│           ├── deployment-diagram.mmd           # Docker Compose container deployment topology
│           ├── entity-relationship-diagram.mmd  # Relational database entity relationships
│           ├── issuance-sequence.mmd            # End-to-end certificate issuance sequence flow
│           ├── certificate-lifecycle.mmd        # FSM states for enrollment and certificate life
│           ├── revocation-crl-sequence.mmd      # Revocation and CRL publication flow
│           └── trust-boundaries.mmd             # Network, application, and HSM security enclaves
├── backend/                                     # [Planned Phase 2] Spring Boot 3 Modular Monolith
│   ├── pom.xml
│   └── src/
└── frontend/                                    # [Planned Phase 2] Vue 3 + TypeScript SPA
    ├── package.json
    └── src/
```

---

## 5. Ten-Phase Development Roadmap

| Phase | Title | Focus Area | Status | Deliverables |
| :---: | :--- | :--- | :---: | :--- |
| **1** | **Requirements, Architecture & Design** | System design baseline, SRS, data model, APIs, threat model | **COMPLETED** | Complete `docs/phase-1/` documentation suite |
| **2** | **Project Setup, DB Foundation & RBAC** | Spring Boot 3, Vue 3, Flyway, MySQL, JWT Auth, RBAC filters | **COMPLETED** | Backend modular core, Flyway V1/V2, 5-role RBAC, Vue SPA, 43 passed tests |
| **3** | **RA Registration & CSR Processing** | Bouncy Castle CSR parser, proof-of-possession, RA review queue | Planned | CSR ingestion, SoD self-approval checks, RA UI |
| **4** | **CA Issuance & Certificate Profiles** | Profile engine, CSPRNG serials, X.509 v3 builder, cert download | Planned | Working certificate issuance & download |
| **5** | **Renewal, Revocation & Repository** | RFC 5280 revocation, renewal workflows, personal dashboard | Planned | Revocation with reason codes, renewal requests |
| **6** | **SoftHSM Integration & Key Protection** | SunPKCS11 provider, SoftHSM2 container, CA key generation | Planned | Zero CA key in memory/DB; token-backed signing |
| **7** | **Validation, CRL & OCSP Services** | Signed X.509 v2 CRLs, path validation API, RFC 6960 OCSP responder | Planned | Automated CRL publication, live OCSP endpoint |
| **8** | **Administration, Audit & Notifications** | Chained HMAC audit log, auditor tool, user CRUD, health metrics | Planned | Tamper-evident audit verification, admin console |
| **9** | **Integration, Security & DR Testing** | E2E Playwright tests, OWASP scan, load test, backup/restore test | Planned | Confirmed RPO <= 1h, RTO <= 4h, test reports |
| **10**| **Deployment, Docs & Demonstration** | Multi-container Docker Compose, user manuals, recorded demo | Planned | Production-ready containerized release |

---

## 6. Phase 2 Quick Start & Verification Guide

### Prerequisites
- **JDK 21 LTS** (Eclipse Adoptium or OpenJDK 21)
- **Node.js 20+ / 24+** and **npm 10+**
- **Docker & Docker Compose** (for local MySQL 8.0 container)

### Step 1: Start Database (Local Dev)
```bash
docker compose up -d
```
*Health check validates MySQL 8.0 on port 3306 with UTF-8 MB4 character set.*

### Step 2: Run Backend Service
```bash
cd backend
mvnw.cmd spring-boot:run
```
*The Spring Boot application starts on port 8080. Flyway automatically runs migrations (`V1__init_auth_schema.sql`, `V2__seed_roles_and_admin.sql`), creates tables, and seeds the 5 primary RBAC roles.*

### Step 3: Run Frontend Single-Page App
```bash
cd frontend
npm install
npm run dev
```
*Vite dev server starts on `http://localhost:5173` with reverse proxy to `http://localhost:8080/api/v1`.*

### Step 4: Run Automated Tests
```bash
# From the repository root in PowerShell with Maven and Java 21 on PATH
& .\backend\verify-mysql.ps1

# Run the Vue unit suite
cd frontend
npm run test:unit

# Verify Frontend Production Build (Typecheck + Vite bundle)
npm run build
```

### SoftHSM2 Development Token Setup
For live cryptographic operations via PKCS#11 during local development:
```bash
# Initialize development token (Slot 1)
softhsm2-util --init-token --slot 0 --label "PKIToken" --pin 123456 --so-pin 87654321
softhsm2-util --init-token --free-slot --label "PkiIssuingCaTestToken" --pin 123456 --so-pin 87654321
```
Environment variables:
- `PKI_HSM_ENABLED=true`
- `PKI_HSM_LIBRARY_PATH=C:/SoftHSM2/lib/softhsm2-x64.dll` (or `/usr/lib/softhsm/libsofthsm2.so` on Linux)
- `PKI_HSM_SLOT_INDEX=1`
- `PKI_HSM_TOKEN_PIN=123456`

### Seed Evaluation Personas
For rapid local evaluation, default test users are provisioned:
| Persona / Role | Username | Initial Password | Permitted Endpoints Scope |
| :--- | :--- | :--- | :--- |
| **CA Administrator** | `admin` | `ChangeMe123!` | `/admin/**`, `/auth/me`, User CRUD, CA init |
| **RA Operator** | `ra_operator` | `ChangeMe123!` | `/auth/me`, CSR reviews, `/api/v1/ca/requests/{id}/issue` |
| **Security Officer** | `sec_officer` | `ChangeMe123!` | `/auth/me`, Dual-approval (Phase 3), Certificates search |
| **Auditor** | `auditor` | `ChangeMe123!` | `/auth/me`, Read-only inspection (Phase 4 & Phase 8) |
| **End Entity** | `end_entity` | `ChangeMe123!` | `/auth/me`, CSR submission, `/api/v1/certificates/my` |

---

## 7. Phase 1 Document Index

Detailed design blueprints are available in the [`docs/phase-1/`](docs/phase-1/) directory:

- [Project Charter](docs/phase-1/01-project-charter.md) — Scope, governance, and business objectives.
- [Software Requirements Specification (SRS)](docs/phase-1/02-srs.md) — Traceable functional and cryptographic requirements.
- [Assumptions & Open Questions](docs/phase-1/03-assumptions-and-open-questions.md) — Operating context and trade-offs.
- [Stakeholders & RBAC Architecture](docs/phase-1/04-stakeholders-and-rbac.md) — Five primary roles and permission matrix.
- [System Architecture](docs/phase-1/05-system-architecture.md) — Hexagonal modular monolith and HSM integration.
- [Data Model & ERD](docs/phase-1/06-data-model.md) — Normalized MySQL 8 relational schema and data dictionary.
- [REST API Contracts](docs/phase-1/07-api-contracts.md) — OpenAPI endpoint schemas, status codes, and OCSP protocol.
- [Workflows & State Machines](docs/phase-1/08-workflows-and-state-machines.md) — 12 operational workflows and lifecycle FSMs.
- [Threat Model & Security Requirements](docs/phase-1/09-threat-model-and-security-requirements.md) — STRIDE analysis and key protection rules.
- [Non-Functional Requirements](docs/phase-1/10-nonfunctional-requirements.md) — Measurable performance targets and RPO/RTO.
- [Acceptance Criteria & Test Strategy](docs/phase-1/11-acceptance-criteria-and-test-strategy.md) — Acceptance criteria and testing pyramid.
- [Ten-Phase Development Roadmap](docs/phase-1/12-development-roadmap.md) — Implementation schedule and MVP boundaries.
- [Requirements Traceability Matrix](docs/phase-1/13-requirements-traceability-matrix.md) — Complete bidirectional traceability matrix.
- [Decisions & Risks](docs/phase-1/14-decisions-and-risks.md) — Architecture Decision Records (ADRs) and risk register.

### Implementation Reports
- [Phase 3 Implementation Report](docs/phase-3/implementation-report.md) — RA Workflow, CSR PoP Verification, Profile Policy & Review Queue.
- [Phase 4 Implementation Report](docs/phase-4/implementation-report.md) — CA Signing Engine, SoftHSM PKCS#11 Integration, X.509 Construction & Repository.

---

## 8. Project Phase Status & Definition of Done

- **Phase 1 (Requirements & Architecture):** COMPLETE.
- **Phase 2 (Project Setup, Database Foundation, Authentication & RBAC):** COMPLETE & VERIFIED.
- **Phase 3 (Registration Authority Workflow & Policy Enforcement):** COMPLETE & VERIFIED (56/56 backend, 18/18 frontend tests passed).
- **Phase 4 (CA Cryptographic Signing Engine & Certificate Repository):** COMPLETE & VERIFIED (77/77 backend, 23/23 frontend tests passed, SoftHSM token signing active).

## Phase 5.1 verification

Read the [independent audit](docs/phase-5/independent-security-audit.md), [remediation and operations report](docs/phase-5/phase-5.1-remediation-report.md) and [OpenSSL transcript](docs/phase-5/interoperability-verification.md). On Windows the verification script requires MySQL Server 8.0 binaries, an isolated initialized SoftHSM test token, Git for Windows OpenSSL and Maven on Java 21. It creates new loopback-only test schemas, runs package with all tests and shuts down its own server. Use -Bin for a nonstandard MySQL bin path and -Port for an unused local port. It writes generated artifacts to backend/target and prints the disposable data path for review. Never point the runner at a production token. Missing required infrastructure fails verification.

## Phase 5 controlled deployment

Run Flyway through Spring Boot against a backed-up database. V7 adds a signing journal and adopts the V5 CRL counter. V6 assumes V5 exists and previous links and revocations are unique. Resolve duplicate data through an audited investigation before migration. Keep the application and DB sessions in UTC. Use the existing Phase 4 PKCS#11 configuration with app.hsm.enabled=true and one active subordinate issuer. The token key must match the issuer certificate. Require cRLSign and digitalSignature for the respective protocols. Do not provision root keys. The test provider is for isolated tests only.

The scheduler checks up to 500 overdue records each minute. Set app.lifecycle.expiration-cron to override the UTC schedule. Expiration occurs strictly after notAfter. Permanent revocation remains terminal, including after expiry. Retain certificates, audit events, revocations and complete CRLs indefinitely. Restrict the application database account to SELECT and INSERT on the event and CRL tables after migration. Archive logs separately under immutable retention.

| Caller | Operation under /api/v1 |
| --- | --- |
| End entity | GET /certificates/my, POST /certificates/{serial}/renew on own active leaf |
| RA operator | Review through existing enrollment and approval routes |
| Independent security officer or CA admin | POST /certificates/{serial}/revoke and POST /crl/generate |
| Officer, admin or auditor | GET /certificates/{serial}/audit, /crl/history, /crl/status and /ocsp/status |
| Public | GET /crl/current, GET /ca/issuer.der and POST /ocsp |

Auditor combinations cannot mutate lifecycle records. Owners report compromise to staff out of band. Staff verify identity and record the incident reference as justification. No private key material belongs in requests. Use permanent leaf reasons 0, 1, 3, 4, 5 or 9. CA and attribute authority compromise (2 and 10), hold and removal (6 and 8), and reserved 7 are excluded.

```sh
curl -H "Authorization: Bearer $TOKEN" "$BASE/api/v1/certificates?profile=TLS_SERVER&owner=alice&status=ACTIVE"
curl -H "Authorization: Bearer $OWNER" -H 'Content-Type: application/json' -d @renew.json "$BASE/api/v1/certificates/$SERIAL/renew"
curl -H "Authorization: Bearer $OFFICER" -H 'Content-Type: application/json' -d '{"reason":"KEY_COMPROMISE","justification":"Incident 123"}' "$BASE/api/v1/certificates/$SERIAL/revoke"
curl -X POST -H "Authorization: Bearer $OFFICER" "$BASE/api/v1/crl/generate"
curl -f "$BASE/api/v1/crl/current" -o issuer.crl
openssl crl -inform DER -in issuer.crl -CAfile issuer.pem -verify -noout -text
openssl ocsp -issuer issuer.pem -cert leaf.pem -url "$BASE/api/v1/ocsp" -no_nonce -CAfile trust.pem -resp_text
```

Use the trusted HTTPS origin for BASE. Supply profileCode, csrPem and optional validityDays in renew.json. Generate a fresh key locally and keep the subject and SAN sequence unchanged. Track the returned requestId in enrollment. Approval and issuance remain separate. Renewal leaves the predecessor active until expiration or revocation. Filters also include commonName, serialNumber, issuer, notBeforeAfter and notAfterBefore using ISO local UTC timestamps.

Automatic publication polls every 15 seconds by default and refreshes ten minutes before nextUpdate. The CA crlValidityHours controls lifetime unless overridden. Use the manual endpoint for emergency publication. A missing, stale or superseded list returns 503. Restore token or database access and retry publication. Check the history after ambiguous commits. An issuer row lock serializes publication with revocation. The per-issuer counter must match committed history before allocation. Never prune history or restore an older database directly into service. Verify the high-water mark and reconcile all events first.

Set PKI_PUBLICATION_ORIGIN to the HTTPS origin without a trailing slash. New certificates receive AIA and CDP paths. Older signed certificates remain unchanged and may require explicit responder and distribution URLs. Configure PKI_TRUSTED_ROOT_SHA256 as the independently verified SHA-256 fingerprint of the DER root. Leave CA_AUTO_BOOTSTRAP_ENABLED disabled outside isolated tests. Validate HTTPS host, path, MIME type, trust chain and reachability from the relying network before use. OCSP accepts one unsigned DER request up to 16 KiB with SHA-1 or SHA-256 CertID, without extensions or nonce. It signs directly with the issuer. No delegated key or cache is used. Wrong issuers receive unauthorized, unknown serials receive signed unknown and unavailable dependencies yield tryLater. Clients must enforce signature and five-minute freshness and fail closed on unavailable status. Limit traffic and body sizes at the ingress.

See the [original implementation record](docs/phase-5/implementation-report.md) for historical results.

## Phase 9.1 release status\n\nControlled demonstration, pilot and production remain on [hold](docs/phase-9/final-release-decision.md). See the [validation API](docs/phase-9/technical-defense-guide.md) and [verification report](docs/phase-9/phase-9.1-closure-report.md).
