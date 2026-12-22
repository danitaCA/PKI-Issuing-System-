# Cryptographic control evidence

Review scope is functional correctness and interoperability. No key extraction testing, mathematical assessment, device attestation or certification.

1. CsrParserService verifies the PKCS#10 signature and ProfileValidationService checks allowed inputs. CaIssuanceService revalidates approval and profile before signing. Proof of possession does not establish entitlement to a name.
2. AuthorityLifecycle and CaAuthorityService mediate import, activation, retirement and incident state. Root signing stays outside the issuing service. Independently compare root fingerprints before import. A synthetic root in the lab grants no organizational trust.
3. Pkcs11HsmAdapter uses the configured token. CertificateBuilderService binds the issuer certificate to the signing public key and verifies the output. SerialNumberGenerator and persistence constraints protect uniqueness. SoftHSM tests cannot prove production device attributes or prove an absence of copies from every process or backup.
4. SigningJournal reserves and records outcomes separately from application persistence. On uncertain completion stop and reconcile the request, serial and signed evidence. Never retry uncertain signing automatically. IssuanceCrashRecoveryIntegrationTest exercises selected paths, not every device or storage failure instant.
5. StatusService serializes publication and verifies signatures and sequence consistency. OCSP performs issuer matching, authoritative lookup, response signing and verification. Nonce extensions are unsupported. Existing interop and rollover tests cover selected current and historical paths. External freshness and client behavior remain separate checks.
6. AuditCustody seals an event prefix. AuditGuard requires verifiable custody when configured or required by stored state. A trusted independent minimum sequence is necessary to establish recency. RecoveryVault and RecoveryGate separate encrypted backup verification from permission to resume service. The Windows drill includes tampered material and rollback checks. No evidence of immutable third-party retention or vendor device recovery.

Authority, journal and vault tests belong to the single backend total. See [standards](standards-traceability-matrix.md) and [execution](final-verification-report.md).
