# Standards crosswalk

Applicable controls for a private issuing CA. Partial means the evidence covers selected behaviors only. Section references identify review targets, not a declaration of conformity.

|Reference and applicable control|Implementation and verification|Result and residual|
|---|---|---|
|[RFC 5280](https://www.rfc-editor.org/rfc/rfc5280) §§4.1.2.2, 4.2.1.3, 4.2.1.6, 4.2.1.9, 4.2.1.12 serial, usage, SAN, constraints, EKU|SerialNumberGenerator, CertificateBuilderService, builder and profile tests|Partial. No exhaustive profile corpus|
|RFC 5280 §§5.1, 5.2.3, 5.3.1 CRL number and reasons|StatusService, StatusServiceTest, OpenSSL in LiveInteropTest|Partial. External distribution and client policy unverified|
|RFC 5280 §6.1 certification path|LiveInteropTest uses Java PKIX and OpenSSL|Partial. General validation endpoint FR-050 unfulfilled|
|[RFC 6960](https://www.rfc-editor.org/rfc/rfc6960) §§2.2, 2.4, 4.1.1, 4.2.1, 4.2.2.2 and 4.4.1 status, dates, CertID, authority and nonce|StatusService and interop tests|Partial. Direct issuer model, extensions rejected, no delegated qualification|
|[RFC 2986](https://datatracker.ietf.org/doc/html/rfc2986) §§4.1–4.2 request and signature|CsrParserService and CsrParserServiceTest|Partial. No exhaustive encoding matrix|
|[PKCS #11 v3.1](https://docs.oasis-open.org/pkcs11/pkcs11-spec/v3.1/os/pkcs11-spec-v3.1-os.html) session, private-key object and signature interfaces, C_Login, C_GenerateKeyPair, C_Sign, CKA_EXTRACTABLE|Pkcs11HsmAdapter via JCA, SoftHsmPkcs11IntegrationTest|Partial. Reference interface only. Provider version, device attributes and vendor compliance unverified|
|[NIST SP 800-57 Part 1 Rev. 5](https://csrc.nist.gov/pubs/sp/800/57/pt1/r5/final) §§5, 7, 8 key use, states, lifecycle|AuthorityLifecycle, RolloverRecoveryTest|Partial. Custody, cryptoperiod approvals and destruction evidence outstanding|
|[FIPS 186-5](https://csrc.nist.gov/pubs/fips/186-5/final) §§5–6 RSA and ECDSA|CertificateBuilderService and provider configuration, interop checks|Not verified for conformance. Require module and approved-mode evidence|
|[OWASP ASVS 5.0.0](https://asvs.owasp.org/) V6, V7, V8, V9 authentication, sessions, access, tokens|SecurityConfig, account and RBAC tests|Partial. MFA and comprehensive session and authorization review open|
|ASVS 5.0.0 V11, V12, V13, V16 cryptography, communication, configuration, logging|PKCS#11 adapter, nginx, ProductionPolicy, AuditCustody|Partial. Production environment and independent logs outstanding|
|[OWASP API Security 2023](https://owasp.org/API-Security/editions/2023/en/0x11-t10/) API1, API2, API3, API5, API6 object, identity and workflow boundaries|Controller matrix, enrollment, user management and approval tests|Partial. No independent adversarial review|
|API4, API7, API8, API9, API10 resource, remote trust, configuration, inventory, supplier data|Ingress limits, Compose, SBOMs and route inventory|Partial. Egress, inventory completeness and supplier acceptance pending|

Public Web PKI certification and CA/Browser Forum compliance are outside this review. See [project traceability](requirements-traceability-matrix.md).
