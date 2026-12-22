# Original requirement traceability

Source identifiers from [SRS](../phase-1/02-srs.md) and additional [RTM](../phase-1/13-requirements-traceability-matrix.md) entries. The SRS wording takes precedence for shared identifiers. Tests are evidence pointers for the control family, not proof of every clause. Partial requires further review. Deferred entries apply to neither lab nor current delivery.

|ID|Control|Applicability|Implementation or boundary|Evidence|Status|Limit|
|---|---|---|---|---|---|---|
|FR-001|CA Initialization & Identity|In scope|CaAuthorityService, AuthorityLifecycle|RolloverRecoveryTest|Partial|Offline ceremony and all export formats unverified|
|FR-002|CA Status Monitoring|In scope|CaAuthorityService, AuthorityLifecycle|RolloverRecoveryTest|Partial|Offline ceremony and all export formats unverified|
|FR-003|CA Key Lifecycle State|In scope|CaAuthorityService, AuthorityLifecycle|RolloverRecoveryTest|Partial|Offline ceremony and all export formats unverified|
|FR-004|Trust Anchor Chain Export|In scope|CaAuthorityService, AuthorityLifecycle|RolloverRecoveryTest|Partial|Offline ceremony and all export formats unverified|
|FR-010|PKCS#10 CSR Submission|In scope|CsrParserService, ProfileValidationService|CsrParserServiceTest|Partial|All profile and encoding combinations unverified|
|FR-011|CSR proof of possession|In scope|CsrParserService|CsrParserServiceTest valid RSA and EC, invalid signature rejection|Pass|Test fixtures only. Entitlement is separate.|
|FR-012|CSR Attribute Parsing|In scope|CsrParserService, ProfileValidationService|CsrParserServiceTest|Partial|All profile and encoding combinations unverified|
|FR-013|End Entity Key Policy Enforcement|In scope|CsrParserService, ProfileValidationService|CsrParserServiceTest|Partial|All profile and encoding combinations unverified|
|FR-014|Requester Association|In scope|CsrParserService, ProfileValidationService|CsrParserServiceTest|Partial|All profile and encoding combinations unverified|
|FR-020|Queued Request Management|In scope|RaController and enrollment services|EnrollmentWorkflowIntegrationTest|Partial|Full approval matrix pending|
|FR-021|Dual-Control Approval Enforcement|In scope|RaController and enrollment services|EnrollmentWorkflowIntegrationTest|Partial|Full approval matrix pending|
|FR-022|Self-approval prohibition|In scope|RaController and CaIssuanceService|EnrollmentWorkflowIntegrationTest.testSelfApprovalProhibited and CaIssuanceServiceTest.shouldBlockSelfApprovedRequest|Pass|Does not establish independence of human operators behind separate accounts.|
|FR-023|Request Rejection|In scope|RaController and enrollment services|EnrollmentWorkflowIntegrationTest|Partial|Full approval matrix pending|
|FR-024|Request Inspection & Modification Constraints|In scope|RaController and enrollment services|EnrollmentWorkflowIntegrationTest|Partial|Full approval matrix pending|
|FR-030|Cryptographic Issuance|In scope|CaIssuanceService and LifecycleController|MySqlWorkflowTest|Partial|All format, concurrency and linkage cases unverified|
|FR-031|Serial Number Uniqueness|In scope|CaIssuanceService and LifecycleController|MySqlWorkflowTest|Partial|All format, concurrency and linkage cases unverified|
|FR-032|Certificate Download & Packaging|In scope|CaIssuanceService and LifecycleController|MySqlWorkflowTest|Partial|All format, concurrency and linkage cases unverified|
|FR-033|Certificate Renewal Request|In scope|CaIssuanceService and LifecycleController|MySqlWorkflowTest|Partial|All format, concurrency and linkage cases unverified|
|FR-034|Certificate Revocation Request|In scope|CaIssuanceService and LifecycleController|MySqlWorkflowTest|Partial|All format, concurrency and linkage cases unverified|
|FR-035|Revocation Processing|In scope|CaIssuanceService and LifecycleController|MySqlWorkflowTest|Partial|All format, concurrency and linkage cases unverified|
|FR-036|Certificate Search & Inventory|In scope|CaIssuanceService and LifecycleController|MySqlWorkflowTest|Partial|All format, concurrency and linkage cases unverified|
|FR-040|Configurable Profile Templates|In scope|ProfileController and ProfileValidationService|ProfilePolicyEnforcementSecurityTest|Partial|Editable templates and all profile types unverified|
|FR-041|Standard Default Profiles|In scope|ProfileController and ProfileValidationService|ProfilePolicyEnforcementSecurityTest|Partial|Editable templates and all profile types unverified|
|FR-042|Validity Duration Clamping|In scope|ProfileController and ProfileValidationService|ProfilePolicyEnforcementSecurityTest|Partial|Editable templates and all profile types unverified|
|FR-050|Path & Chain Validation|In scope|StatusService|LiveInteropTest|Fail|No dedicated path validation controller identified|
|FR-051|Revocation Status Evaluation|In scope|StatusService|LiveInteropTest|Partial|No dedicated path validation controller identified|
|FR-060|RFC 5280 CRL Format|In scope|StatusService|StatusServiceTest and LiveInteropTest|Partial|Public distribution and full protocol coverage pending|
|FR-061|Scheduled CRL Generation|In scope|StatusService|StatusServiceTest and LiveInteropTest|Partial|Public distribution and full protocol coverage pending|
|FR-062|On-Demand CRL Generation|In scope|StatusService|StatusServiceTest and LiveInteropTest|Partial|Public distribution and full protocol coverage pending|
|FR-063|CRL File Distribution Point|In scope|StatusService|StatusServiceTest and LiveInteropTest|Partial|Public distribution and full protocol coverage pending|
|FR-065|RFC 6960 OCSP Responder|In scope|StatusService|StatusServiceTest and LiveInteropTest|Partial|Public distribution and full protocol coverage pending|
|FR-066|OCSP Signing Key|In scope|StatusService|StatusServiceTest and LiveInteropTest|Partial|Public distribution and full protocol coverage pending|
|FR-067|OCSP Status Codes|In scope|StatusService|StatusServiceTest and LiveInteropTest|Partial|Public distribution and full protocol coverage pending|
|FR-070|PKCS#11 Integration|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Partial|Software provider only|
|FR-071|On-Token CA Key Generation|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Partial|Software provider only|
|FR-072|Zero Private Key Exposure|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Partial|Software provider only|
|FR-073|HSM Session & Slot Management|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Partial|Software provider only|
|FR-074|SoftHSM Development Parity|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Partial|Software provider only|
|FR-080|User & Role Administration|In scope|AdminUserController and Operations|MonitoringTest and UserManagementIntegrationTest|Partial|Full administration surface pending|
|FR-081|System Configuration Parameters|In scope|AdminUserController and Operations|MonitoringTest and UserManagementIntegrationTest|Partial|Full administration surface pending|
|FR-082|Health & Metrics Endpoints|In scope|AdminUserController and Operations|MonitoringTest and UserManagementIntegrationTest|Partial|Full administration surface pending|
|FR-083|HSM Connectivity Health Check|In scope|AdminUserController and Operations|MonitoringTest and UserManagementIntegrationTest|Partial|Full administration surface pending|
|FR-090|Email / Event Notification Hooks|In scope|Operations|MonitoringTest|Not verified|External delivery unverified|
|FR-100|Immutable Audit Event Logging|In scope|AuditCustody and AuditGuard|RolloverRecoveryTest|Partial|Seals do not prove per-event HMAC, immutable retention or export|
|FR-101|Audit Trail Integrity|In scope|AuditCustody and AuditGuard|RolloverRecoveryTest|Not verified|Seals do not prove per-event HMAC, immutable retention or export|
|FR-102|Audit Reporting & Export|In scope|AuditCustody and AuditGuard|RolloverRecoveryTest|Not verified|Seals do not prove per-event HMAC, immutable retention or export|
|FR-110|Database Backup Initiation|In scope|RecoveryVault|RolloverRecoveryTest|Partial|Vendor HSM recovery outstanding|
|FR-111|HSM Backup Protocol Documentation|In scope|RecoveryVault|RolloverRecoveryTest|Partial|Vendor HSM recovery outstanding|
|SR-001|Strong Authentication|In scope|SecurityConfig and controller policy|AuthenticationIntegrationTest and RbacAuthorizationIntegrationTest|Partial|See session and role matrix. Production identity controls pending|
|SR-002|Password Security|In scope|SecurityConfig|BCryptPasswordEncoder(12), PasswordEncoderTest|Partial|Only work factor confirmed|
|SR-003|Session Invalidation & Expiration|In scope|SecurityConfig and controller policy|AuthenticationIntegrationTest and RbacAuthorizationIntegrationTest|Partial|See session and role matrix. Production identity controls pending|
|SR-004|Account Lockout & Brute Force Protection|In scope|SecurityConfig and controller policy|AuthenticationIntegrationTest and RbacAuthorizationIntegrationTest|Partial|See session and role matrix. Production identity controls pending|
|SR-005|Least Privilege|In scope|SecurityConfig and controller policy|AuthenticationIntegrationTest and RbacAuthorizationIntegrationTest|Partial|See session and role matrix. Production identity controls pending|
|SR-006|Approval separation|In scope|CaIssuanceService.revalidateApprovalHistory|Distinct approved reviewer count for dual-control profiles and self-approval tests|Partial|Independent profile classification and multi-role review pending.|
|SR-007|Resource Ownership|In scope|SecurityConfig and controller policy|AuthenticationIntegrationTest and RbacAuthorizationIntegrationTest|Partial|See session and role matrix. Production identity controls pending|
|SR-008|Transport Layer Security|In scope|SecurityConfig and controller policy|AuthenticationIntegrationTest and RbacAuthorizationIntegrationTest|Partial|See session and role matrix. Production identity controls pending|
|SR-009|Database Data Protection|In scope|SecurityConfig and controller policy|AuthenticationIntegrationTest and RbacAuthorizationIntegrationTest|Partial|See session and role matrix. Production identity controls pending|
|SR-010|Zero CA Key In Database|In scope|SecurityConfig, nginx and API handlers|Deployment inspection|Partial|No exhaustive web assurance|
|SR-011|Cross-Site Scripting [XSS] Prevention|In scope|SecurityConfig, nginx and API handlers|Deployment inspection|Partial|No exhaustive web assurance|
|SR-012|Cross-Site Request Forgery [CSRF] Defense|In scope|SecurityConfig, nginx and API handlers|Deployment inspection|Partial|No exhaustive web assurance|
|SR-013|Input Sanitization & Injection Defense|In scope|SecurityConfig, nginx and API handlers|Deployment inspection|Partial|No exhaustive web assurance|
|SR-014|Rate Limiting & DoS Defense|In scope|SecurityConfig, nginx and API handlers|Deployment inspection|Partial|No exhaustive web assurance|
|HR-001|PKCS#11 API Standard|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Partial|No device attestation|
|HR-002|Non-Exportable CA Keys|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Partial|No device attestation|
|HR-003|Cryptographic Isolation|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Partial|No device attestation|
|HR-004|PIN & Credential Isolation|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Partial|No device attestation|
|HR-005|SoftHSM v2 Emulation|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Partial|No device attestation|
|HR-006|Production HSM Portability|In scope|Pkcs11HsmAdapter|SoftHsmPkcs11IntegrationTest|Not verified|No device attestation|
|VR-001|RFC 5280 Path Validation|In scope|StatusService|LiveInteropTest|Partial|General validation, lookup capacity and HA unverified|
|VR-002|High-Performance CRL Lookup|In scope|StatusService|LiveInteropTest|Partial|General validation, lookup capacity and HA unverified|
|VR-003|OCSP Responder High Availability|In scope|StatusService|LiveInteropTest|Not verified|General validation, lookup capacity and HA unverified|
|VR-004|Authoritative Revocation Timestamps|In scope|StatusService|LiveInteropTest|Partial|General validation, lookup capacity and HA unverified|
|NFR-001|Issuance Throughput|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Fail|Sustained 10/s or OCSP target not established|
|NFR-002|Validation Response Latency|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Not verified|Shared host, no production capacity or availability proof|
|NFR-003|OCSP Response Latency|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Fail|Sustained 10/s or OCSP target not established|
|NFR-004|CRL Generation Duration|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Not verified|Shared host, no production capacity or availability proof|
|NFR-005|System Uptime Target|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Not verified|Shared host, no production capacity or availability proof|
|NFR-006|Transaction Atomicity|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Partial|Shared host, no production capacity or availability proof|
|NFR-007|Database Capacity|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Not verified|Shared host, no production capacity or availability proof|
|NFR-008|Modular Architecture|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Partial|Shared host, no production capacity or availability proof|
|NFR-009|Automated Test Coverage|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Not verified|Shared host, no production capacity or availability proof|
|IR-001|LDAP / Active Directory [Deferred]|Deferred|Controllers and integration boundary|Route inventory|Not applicable|Third-party integration outside lab|
|IR-002|SIEM Log Streaming [Deferred]|Deferred|Controllers and integration boundary|Route inventory|Not applicable|Third-party integration outside lab|
|IR-003|RESTful API Integration|In scope|Controllers and integration boundary|Route inventory|Partial|Third-party integration outside lab|
|COMP-001|RFC 5280|In scope|CA stack|Standards matrix|Partial|No certification|
|COMP-002|RFC 6960|In scope|CA stack|Standards matrix|Partial|No certification|
|COMP-003|RFC 2986 / PKCS#10|In scope|CA stack|Standards matrix|Partial|No certification|
|COMP-004|NIST SP 800-57|In scope|CA stack|Standards matrix|Partial|No certification|
|COMP-005|FIPS 140-2 / FIPS 140-3|In scope|CA stack|Standards matrix|Not verified|No certification|
|COMP-006|CA/Browser Forum Baseline Requirements|In scope|CA stack|Standards matrix|Not verified|No certification|
|ALR-001|Comprehensive Security Event Catalog|In scope|AuditCustody and Operations|MonitoringTest and rollover drill|Partial|No independent immutable storage|
|ALR-002|Audit Record Content|In scope|AuditCustody and Operations|MonitoringTest and rollover drill|Partial|No independent immutable storage|
|ALR-003|Tamper-Evidence Chaining|In scope|AuditCustody and Operations|MonitoringTest and rollover drill|Partial|No independent immutable storage|
|ALR-004|Audit Immutability|In scope|AuditCustody and Operations|MonitoringTest and rollover drill|Partial|No independent immutable storage|
|ALR-005|Export & Retention|In scope|AuditCustody and Operations|MonitoringTest and rollover drill|Partial|No independent immutable storage|
|BDR-001|Database Backup|In scope|RecoveryVault and RecoveryGate|RolloverRecoveryTest|Partial|No production RPO, RTO or key ceremony evidence|
|BDR-002|Recovery Point Objective [RPO]|In scope|RecoveryVault and RecoveryGate|RolloverRecoveryTest|Not verified|No production RPO, RTO or key ceremony evidence|
|BDR-003|Recovery Time Objective [RTO]|In scope|RecoveryVault and RecoveryGate|RolloverRecoveryTest|Not verified|No production RPO, RTO or key ceremony evidence|
|BDR-004|Air-Gapped Key Ceremony|In scope|RecoveryVault and RecoveryGate|RolloverRecoveryTest|Not verified|No production RPO, RTO or key ceremony evidence|
|AC-001|CA Initialization|In scope|CA workflow|EnrollmentWorkflowIntegrationTest and LiveInteropTest|Partial|End-to-end lab scope only|
|AC-002|CSR Validation|In scope|CA workflow|EnrollmentWorkflowIntegrationTest and LiveInteropTest|Partial|End-to-end lab scope only|
|AC-003|RA Separation of Duties|In scope|CA workflow|EnrollmentWorkflowIntegrationTest and LiveInteropTest|Partial|End-to-end lab scope only|
|AC-004|HSM Certificate Issuance|In scope|CA workflow|EnrollmentWorkflowIntegrationTest and LiveInteropTest|Partial|End-to-end lab scope only|
|AC-005|Certificate Revocation & CRL|In scope|CA workflow|EnrollmentWorkflowIntegrationTest and LiveInteropTest|Partial|End-to-end lab scope only|
|AC-006|Chain Validation|In scope|CA workflow|EnrollmentWorkflowIntegrationTest and LiveInteropTest|Partial|End-to-end lab scope only|
|AC-007|Audit Log Integrity|In scope|CA workflow|EnrollmentWorkflowIntegrationTest and LiveInteropTest|Partial|End-to-end lab scope only|
|AC-008|Zero Key Leakage|In scope|CA workflow|EnrollmentWorkflowIntegrationTest and LiveInteropTest|Not verified|End-to-end lab scope only|
|CR-002|RSA key support (2048, 3072, 4096-bit)|In scope|CertificateBuilderService|CertificateBuilderServiceTest|Partial|All key and SAN combinations unverified|
|CR-003|ECDSA curve support (secp256r1, secp384r1)|In scope|CertificateBuilderService|CertificateBuilderServiceTest|Partial|All key and SAN combinations unverified|
|CR-006|BasicConstraints cA=false for end entities|In scope|CertificateBuilderService|CertificateBuilderServiceTest|Partial|All key and SAN combinations unverified|
|CR-013|Subject Alternative Name (SAN) support|In scope|CertificateBuilderService|CertificateBuilderServiceTest|Partial|All key and SAN combinations unverified|
|NFR-PERF-01|Issuance throughput >= 10 certs/sec (SoftHSM)|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Fail|Sustained 10/s or OCSP target not established|
|NFR-PERF-03|OCSP response latency <= 25 ms (p95)|In scope|Runtime and MySQL|Phase 8.1 benchmark and regression|Fail|Sustained 10/s or OCSP target not established|
|IR-004|Time Stamping Authority (RFC 3161)|Deferred|Controllers and integration boundary|Route inventory|Not applicable|Third-party integration outside lab|
