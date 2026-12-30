# Developer mastery guide

Work in the [isolated environment](TECHNICAL_HANDOVER.md). The implementation is frozen. Use source reading, test fixtures, local diagrams and throwaway exercises. Never use real identities or root keys. Avoid recording credentials, private fields, CSRs with personal details or token contents in debugger output.

## How to read the system

Start at [Java sources](../backend/src/main/java/com/pki/ca), [test sources](../backend/src/test/java/com/pki/ca), [migrations](../backend/src/main/resources/db/migration) and [Vue sources](../frontend/src). Class names below correspond to Java files. Controllers are in controller, application logic in service, integrations in crypto and ops. Compare JPA entities with SQL in JdbcTemplate callers. An entity-only diagram misses the signing journal, recovery gate and alerts.

Trace a single synthetic leaf using **request ID → issuer ID plus serial → revocation record → published evidence**. The user ID identifies an actor. The issuer ID identifies a signing generation. A serial alone cannot explain trust across generations.

~~~mermaid
flowchart LR
  UI[Vue client] --> Edge[nginx]
  Edge --> Auth[Spring Security]
  Auth --> Enroll[Enrollment and RA]
  Enroll --> DB[(MySQL)]
  Auth --> Issue[Issuance and journal]
  Issue --> DB
  Issue --> Token[PKCS#11]
  Auth --> Status[Validation and status]
  Status --> DB
  Status --> Token
  Ops[Operations and custody] --> DB
  Prom[Prometheus] --> Ops
  Graf[Grafana] --> Prom
~~~

The token connection on the status path serves signed publication and responses. Local leaf verification uses public keys and authoritative database state. The offline root is deliberately outside the online request path.

## 1. Configuration and persistence

**Read** application.yml, application-test.yml, application-dev.yml, ops/ProductionPolicy.java and migrations V1–V9. Trace datasource selection, Flyway installation and Hibernate validation before looking at endpoints. V1–V2 establish account and configuration state. V3 adds enrollment, V4 issuance, V5–V6 lifecycle, V7 the journal, V8 generations and V9 operations.

**Reason about failure.** A database connection error during startup can surface as a web or authentication bean failure. Follow the deepest cause and verify the active schema and migration history. Editing a historical migration can invalidate checksums.

**Practice.** Run FlywayMigrationAndSchemaTest and MySqlMigrationAndPersistenceIntegrationTest through the harness. Draw the foreign keys between users, enrollment_requests, certificates and ca_authorities. Explain why a database outage during an HTTP request differs from an initialization failure.

## 2. Client, authentication and authorization

**Read** frontend/src/router/index.ts, stores/auth.ts, api/client.ts and views/LoginView.vue. Follow controller/AuthController, service/AuthService, security/JwtTokenProvider, JwtAuthenticationFilter, CustomUserDetailsService and config/SecurityConfig. Compare the login, refresh, me and logout routes. Map roles, users, user_roles and user_tokens to the principal and service decisions.

**Design check.** A route guard guides navigation. The trusted decision belongs to server-side request, role and ownership checks. Separate the operator TLS boundary from the account session. A valid token cannot prove current MFA or independent operator identity.

**Practice.** Trace AuthenticationIntegrationTest, RefreshTokenSecurityTest, RbacAuthorizationIntegrationTest and authStore.spec.ts. Write a decision table for unauthenticated, wrong role, wrong owner and allowed requests. Explain which layer produced each denial using sanitized HTTP status only.

## 3. PKCS#11 and the issuer lifecycle

**Read** crypto/CryptoProvider, Pkcs11HsmAdapter and SerialNumberGenerator, then CaManagementController, IssuerController, AuthorityLifecycle, CaAuthorityService and IssuerPolicy. A CA administrator requests a key and CSR. The token provides a handle. Offline custodians certify the public key. Import binds the issued certificate and chain to the pending CA. The security officer confirms the issuer fingerprint before activation.

**State and controls.** Inspect ca_authorities, ca_control and ca_incidents. Distinguish the trusted root pin, issuer certificate fingerprint, slot list index and alias. The activation transaction changes the active generation. A retiring issuer can still serve status for previously issued leaves. A wrong chain, absent token, expired key or unapproved cutover must block the affected operation.

**Practice.** Follow SoftHsmPkcs11IntegrationTest, RootCaIsolationSecurityTest, TrustChainVerificationTest and RolloverRecoveryTest. Draw two generations with the correct issuer and CRL URLs. Explain why the temporary marker certificate cannot become a trust anchor and why exporting a CSR never requires exporting the signing key.

## 4. CSR, profiles and registration authority

**Read** views/EnrollmentView.vue, views/RaQueueView.vue, api/enrollment.ts, EnrollmentController, RaController, CsrParserService, ProfileValidationService, CertificateProfileService and EnrollmentService. Follow csrPem, profileCode and validityDays from submission to the enrollment request. Review the profile against the requested public key and identities, then trace approveRequest, rejectRequest and cancelRequest.

**State and controls.** Relate certificate_profiles, enrollment_requests and request_approvals. A valid CSR signature demonstrates possession of a key. An authorized reviewer must separately establish entitlement to requested names. Confirm the configured review stages and prevent an invalid state transition from reaching issuance.

**Practice.** In CsrParserServiceTest, ProfilePolicyEnforcementSecurityTest and EnrollmentWorkflowIntegrationTest find one rejection at each layer. Reconstruct the state table for an accepted request and a rejected request. Identify the last durable write in each case.

## 5. Issuance, serialization and crash recovery

**Read** CertificateController, CaIssuanceService, CertificateBuilderService, SigningJournal and RecoveryGate. Trace POST /api/v1/ca/requests/{id}/issue from approval through issuer eligibility, serial allocation, signature, stored certificate and response. Inspect issuance_attempts and signing_journal alongside certificates. Locate the calls to lookup, reserve and record.

**Design check.** A token signature cannot be rolled back by a failed database transaction. The journal makes incomplete work visible. Separate a reservation with uncertain outcome from a recorded signed certificate that can be reconciled. Never clear a journal row or manually resubmit merely because the client timed out.

**Practice.** Step through IssuanceCrashRecoveryIntegrationTest, CaIssuanceServiceTest and CertificateBuilderServiceTest. Sketch failure points before signing, after signing and after persistence. For each, identify what proves the issuer, serial and existing signed bytes. Compare key usage, SAN and validity in the saved leaf with the approved request using OpenSSL.

## 6. Validation, status and revocation

**Read** views/ValidationView.vue, ValidationController, CertificateValidationService, LeafIdentity and IssuerPolicy. Trace the bounded PEM or DER body to date, algorithm, key usage, EKU and optional DNS checks. The path uses an active or retiring local issuer and a pinned root. Java PKIX checks the chain. The local query checks exact certificate identity, issuer eligibility and revocation state using certificates, ca_authorities and revocation_records.

**Decision rule.** A signature can remain correct after revocation. Require VALID, GOOD and valid=true. Missing status or trust cannot establish success. The synthetic in-memory pin does not survive restart. For persistent environments configure authenticated trust explicitly. Choosing no DNS expectation leaves hostname matching unchecked.

**Practice.** Compare CertificateValidationTest, LiveInteropTest and validation.spec.ts. Build a truth table for the same valid leaf, a mismatched SAN, a revoked leaf and unavailable status. Locate the early return for each. Explain why a public endpoint can enforce trust without accepting a caller-supplied root.

## 7. CRL, OCSP and expiration

**Read** LifecycleController, StatusController, StatusService, CrlPublication and ExpirationService. Follow revocation into revocation_records, then the publication path through crl_sequences and crl_records. Locate how an OCSP request is bound to its issuer. Compare signed status with the local validation result and the time of the last CRL publication.

**Failure model.** Database revocation, client-visible status and publication are distinct observations. A stale CRL, unavailable signer or wrong issuer makes relying-party evidence unreliable. Preserve the last signed artifacts and investigate freshness rather than treating an unavailable status as GOOD.

**Practice.** Use StatusServiceTest, ExpirationTest, LiveInteropTest and lifecycle.spec.ts. In the disposable workflow verify the serial in the CRL and compare the OCSP results before and after revocation. Explain what an issuer-only OpenSSL chain check omits.

## 8. Monitoring, audit and recovery

**Read** HealthController, ops/Operations, Signals, AlertStore, AuditCustody, AuditGuard, service/RecoveryVault and RecoveryGate. Trace the scheduled probe into the operations snapshot and Prometheus data. Relate ops_job, ops_alert, ops_backup, ops_custody, audit_events and ca_control. Compare administration access with the private metrics path.

**Design check.** Readiness, degradation and acknowledgement have different meanings. A fresh empty database raises BACKUP_OVERDUE. Only an eligible verified backup advances freshness. A scheduled probe can hold refresh admission. An independent seal and authenticated checkpoint help detect inconsistent restore state. A local custodian cannot prove independent immutable retention.

**Practice.** Read MonitoringTest, CheckpointTest, BackupPolicyTest and RolloverRecoveryTest. Reconstruct the outage, acknowledgement, reauthentication and resolution sequence. Compare missing, verified and aged backup states using the existing test clock. Record what is checked before a restore can leave restriction. Explain why a passing restore does not establish production RPO.

## 9. Reconstruct and defend the workflow

Start with a blank page. Draw the request, approval, signing, validation, revocation and recovery paths without copying the diagram. Annotate every trust boundary, durable write, irreversible operation and actor. Compare the result with [exercise.mjs](../deploy/exercise.mjs) and the [test harness](../backend/verify-mysql.ps1).

For a focused Windows exercise from the repository root use the same isolated prerequisites as the handover.

~~~powershell
powershell.exe -NoProfile -File ./backend/verify-mysql.ps1 -Tests 'CertificateValidationTest,LiveInteropTest' -CompactDatabase
~~~

Check the selected test names and counts. A focused run overwrites the harness log. Preserve sanitized summaries separately. Finish by explaining which observations support the current HOLD decisions and which new evidence would be needed to close one [register](SECURITY_MAINTENANCE_REGISTER.md) item. A passing happy path alone is insufficient.
