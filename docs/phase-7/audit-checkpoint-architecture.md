# Independent audit custody

## Security boundary

The Phase 6 application inserted audit rows without populating the nullable prev_hash and record_hash columns. Its disaster recovery witness covers a database snapshot. A witness kept alongside a snapshot can be rolled back with it. V9 adds a consistency floor in ops_custody. **The independent evidence is the external seal series, key custody and separately recorded sequence minimum.** The database row alone provides no independence.

AuditCustody uses the JDK HmacSHA256 implementation. The keyed genesis binds the deployment id. Each row in increasing audit_events.id order binds the previous digest and every column, encoded with a four-byte length or a distinct null marker. Numeric identity gaps are permitted. Use consistent UTC JDBC configuration, application version and schema. A seal authenticates version, deployment, monotonically increasing sequence, final event id, UTC timestamp, chain digest and the prior seal MAC. Verification checks all sequence links, timestamps, system id, authenticated minimum, latest prefix contents and database floor. A mismatched key, modified or missing file, duplicate generation, older database or unexpected prefix fails closed. No automatic first seal is created.

Only the sealed prefix is covered. Later rows appear as an unsealed count. The first seal cannot prove prior history. Review imported evidence and compare independent records before accepting genesis. This is periodic checkpointing, not transactional protection for events between seals. A malicious party controlling the application key, external store and pinned sequence together can defeat this model. Production requires separate administrators, protected or hardware-backed credentials, independent read-only replication for the verifier and immutable append-only custody with a separately authenticated high-water register.

## Controlled ceremony

1. Stop writers, including schedulers. Have the auditor and security officer review the event stream and incident register. Provision a separate absolute directory on an independently managed volume outside all ordinary backups. Give the custodian create permission and the application read-only access. Provision a separate 32-byte random binary key file outside the directory and backup root. Do not pass the key through command arguments.
2. Supply PKI_AUDIT_DIR, PKI_AUDIT_KEY_FILE, PKI_SYSTEM_ID, PKI_AUDIT_MIN_SEQUENCE and PKI_AUDIT_MAX_SECONDS. Use 1 for the authorized first sequence. The maximum age defaults to 86400 seconds. The application must not inherit PKI_CUSTODIAN_USER or PKI_CUSTODIAN_PASSWORD. For the CLI supply these from the custodian secret store, along with PKI_MYSQL_PORT. Limit the account to read the event table and read/update the consistency floor.
3. Run on the secured database host using Java 21. Use the reviewed V9 application jar. The numeric argument is the previously authorized sequence. Only a first ceremony may use zero.

~~~powershell
$jar='backend/target/pki-issuing-ca-1.0.0-SNAPSHOT.jar'
java '-Dloader.main=com.pki.ca.ops.AuditCustody' -cp $jar org.springframework.boot.loader.launch.PropertiesLauncher $schema 0
java '-Dloader.main=com.pki.ca.ops.AuditCustody' -cp $jar org.springframework.boot.loader.launch.PropertiesLauncher $schema verify
~~~

4. Record the returned sequence, sealed position and UTC time in an independent signed register. Pin the latest approved sequence externally on every application and recovery host. For each next ceremony pass the current sequence instead of zero. The custodian may extend authentic aged evidence after independent review. Do not replace a partial or missing seal automatically. Preserve it and investigate.
5. Deployment must explicitly require custody. Production policy enforces required verification before normal service and rejects writable custody roots. In development, no configured store and a zero floor report UNKNOWN. Once initialized, a nonzero database floor also requires verification. Use app.ops.audit-required=true independently of database contents to prevent rollback to a pre-enrollment database. Required verification failures block the protected issuance, activation, staging, initialization, CRL signing and OCSP methods. Keep containment available. Recompute cost grows with history. Measure before scaling and fail closed on timeouts.

On restore provide the same independently controlled inputs, including APP_OPS_AUDIT_REQUIRED=true, to RecoveryVault. A snapshot behind the latest seal cannot be released by matching only the database witness. Recover authoritative data first. Recheck before admitting traffic. To rotate the HMAC key preserve the prior key and sealed history in escrow, verify the entire prefix under the old key, and perform a separately reviewed custody migration. There is no automatic replacement or reinitialization shortcut.
