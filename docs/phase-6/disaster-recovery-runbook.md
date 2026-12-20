# Development disaster recovery runbook

The proposed **RPO ≤ 1 hour** and **RTO ≤ 4 hours** are objectives. Schedule coordinated snapshots at least hourly and after rollover or incidents, plus continuous independent logging and monitored off-host replication. Offline snapshots require downtime. Production needs a compatible physical backup and transaction-log system with tested point-in-time replay. Losing even a single revocation or signature is unacceptable for release regardless of the RPO.

## Before the incident

1. Separate the backup, recovery and approval roles in the OS, database and vault. Fence all writers and HTTP traffic. Verify UTC, schema V8, fresh signed CRLs, absence of incomplete requests in the journal and the trusted parent. Record the last audit, serial reservations, revocations and per-issuer CRL numbers independently.
2. Package the reviewed build. Use Java 21, matching MySQL client tools and the SoftHSM version from the deployment inventory. Supply PKI_MYSQL_BIN, PKI_MYSQL_PORT, PKI_MYSQL_USER and PKI_MYSQL_PASSWORD through a protected operator session. The CLI uses loopback. Give the principal rights only to the named schema. Use protected files with separate 32-byte random keys, outside the store and archive tree. The following examples assume preapproved absolute paths and an unused vault directory.

~~~powershell
.\backend\recovery.ps1 backup -Schema $source -Vault $vault -Store $closedTokenDirectory -DataKey $databaseKeyFile -TokenKey $tokenKeyFile -WritersFenced
~~~

3. Escrow the checkpoint independently. Verify that both artifacts exist, replicate them under retention lock, and sign the register entry. A failed snapshot can leave the source restricted. Do not override the flag. Preserve it and investigate with custodians. After any new writes, reconcile the intervening history before authorizing an older snapshot.

## Respond and recover

1. Isolate the failed node. For a server outage with intact authoritative data, redeploy the verified binary and configuration, then verify issuer fingerprints, token connectivity, approvals, journal and status. For a transient token outage restore connectivity and the original slot mapping. Never bootstrap a substitute. For a lost key or suspected compromise see the [incident checklist](ca-compromise-response.md).
2. For loss of the database or token, leave the original untouched. Select an isolated host, new empty schema, private staging parent and nonexistent token destination. Independently confirm the current authorized checkpoint and absence of later state. Stop on any uncertainty. Obtain explicit approval from an incident officer and key custodian. The switches below attest to completed manual controls. They do not authenticate people.
3. Restore both authenticated archives. A partial restore is disposable. Keep the application stopped and unreachable, including during schema creation.

~~~powershell
.\backend\recovery.ps1 restore -Schema $target -Vault $vault -Store $newStore -DataKey $databaseKeyFile -TokenKey $tokenKeyFile -Checkpoint $witness -WritersFenced -IndependentApproval
~~~

4. Verify the restricted flag and inspect the journal, chain fingerprints, highest committed serial reservations, historical CRL numbers, revocation inventory and audit register. Compare signed deployment settings. If later state exists, recover it through a separately validated incident procedure. This tool does not replay transaction logs. Where authoritative history cannot be established, quarantine the target, escalate and plan a fresh CA under root control.
5. Configure SOFTHSM2_CONF exclusively for the new directory. Verify its token identity. Supply RECOVERY_LIBRARY, RECOVERY_SLOT and RECOVERY_PIN securely. Confirm the 64-hex root SHA-256 against a separate root record. The release operation repeats the digest, validates live signing challenges, chains and publication state and clears restriction only on success.

~~~powershell
.\backend\recovery.ps1 release -Schema $target -Vault $vault -Store $newStore -Checkpoint $witness -RootFingerprint $rootDigest -WritersFenced -IndependentApproval
~~~

6. Start only in the isolated network, with bootstrap disabled. Check both generations via Java PKIX, OpenSSL, CRLs and OCSP. Exercise a controlled issuance and next CRL, inspect audit events and verify unique serials. Revoke or rotate restored sessions and service secrets under incident policy. Obtain final approval before routing traffic. Keep the previous node fenced to prevent split-brain. Record times, losses, manual decisions and exceptions.
