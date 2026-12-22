# STRIDE review

Extends [Phase 1](../phase-1/09-threat-model-and-security-requirements.md). Browser and relying parties reach an HTTPS edge. JSON enrollment, approval and issuance cross application and database boundaries. Signed objects cross the PKCS#11 boundary. Public downloads and status are consumed outside the organization. A separate offline ceremony binds the subordinate to a root. Operations, monitoring, database restore and checkpoint custodians have different trust and availability requirements.

|Threat and asset|Control and existing evidence|Residual action|
|---|---|---|
|Spoofing administrators or stolen browser sessions|BCrypt and account controls, AuthenticationIntegrationTest and RefreshTokenSecurityTest|External MFA and independently verified privilege withdrawal|
|Elevation by insider, profile changes or unauthorized issuance|Role gates, profile checks, approval revalidation, EnrollmentWorkflowIntegrationTest and ProfilePolicyEnforcementSecurityTest|Dual-role and per-object sign-off, governance of template updates|
|Tampering with database or suppressed revocation|Journal, transaction locks, issuer-bound CRL and OCSP, MySqlWorkflowTest and StatusServiceTest|Independent reconciliation against last trusted state after restore|
|Repudiation, rollback or event removal|Authenticated external seals, RolloverRecoveryTest|Independent append-only storage, trusted latest sequence and loss alarms|
|Information disclosure of key, PIN or backup|Provider handles, encrypted vault, disposable token tests|Physical module assurance, split custody, retention and log review|
|Trust-anchor substitution or CA compromise|Offline ceremony, key binding, authority states, RootCaIsolationSecurityTest|Out-of-band fingerprint validation, compromise drill with real operators|
|Status manipulation or stale distribution|Signed status with time and issuer checks, LiveInteropTest|External publication monitoring and relying-party enforcement|
|Service loss through provider outage or resource pressure|Pool and workload bounds, operational alarms, prior capacity tests|Hardware failover, capacity and availability exercises|
|Host or supplier compromise across all categories|Non-root services, segmentation, SBOM and signed updates|A compromised signer host remains a privileged principal. Require host hardening, isolated administration and provenance verification.|

Threats are design scenarios. No likelihood or exploitability was experimentally established.
