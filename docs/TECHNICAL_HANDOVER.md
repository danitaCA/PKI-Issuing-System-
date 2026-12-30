# Technical handover · isolated engineering use

Start with [project status](PROJECT_STATUS.md). Run commands from the repository root in a fresh Windows PowerShell session. Stop on nonzero exit or an unexpected identity, fingerprint, database or target. Keep credentials, tokens, backups, private material and raw logs outside version control and synchronized folders. Use a private temporary account and synthetic identities only.

## Reproduce local development

Install JDK 21, Maven, MySQL Server 8.0 binaries, Git for Windows with OpenSSL, SoftHSM2 x64, Node 24.15 or a compatible later release, npm and Docker Desktop with Linux amd64 containers. Check `java -version`, `mvn.cmd -version`, `node --version`, `docker compose version`. The scripts expect Git OpenSSL under C:/Program Files/Git/usr/bin and SoftHSM2 under C:/SoftHSM2. Do not use an existing CA token store.

1. Point SOFTHSM2_CONF at a private configuration with `directories.tokendir` set to a new empty absolute directory using forward slashes and `objectstore.backend = file`. Verify the path and empty slot list first. Only in this new store initialize the synthetic fixtures interactively. Use the dedicated test fixture settings required by SoftHsmPkcs11IntegrationTest. Never reuse them elsewhere.
2. Verify slot **list order**. The integration test expects PKIToken at index 0 and PkiIssuingCaTestToken at index 1. Token IDs can change after initialization. Check the labels. The application test profile reads SOFTHSM2_LIB, SOFTHSM2_SLOT_INDEX and SOFTHSM2_PIN. Supply the matching test PIN through the protected process environment.
3. Reserve loopback port 33951. The verification harness creates its own data directory, principals and schemas, runs Flyway and Maven package, then shuts down its MySQL process. Use its -Bin argument for a different MySQL binary directory. Retain sanitized results and remove only its reported disposable directory after shutdown. For an independently managed development database, application-dev.yml uses DB_HOST, DB_PORT, DB_NAME, DB_USER and DB_PASSWORD. Use an isolated schema, UTC and a dedicated user. Keep the development JDBC configuration on loopback. Leave Flyway enabled and Hibernate validation intact.

~~~powershell
& C:/SoftHSM2/bin/softhsm2-util.exe --show-slots
# Only in the verified empty store
& C:/SoftHSM2/bin/softhsm2-util.exe --init-token --free-slot --label PKIToken
& C:/SoftHSM2/bin/softhsm2-util.exe --init-token --free-slot --label PkiIssuingCaTestToken
& C:/SoftHSM2/bin/softhsm2-util.exe --show-slots
powershell.exe -NoProfile -File ./backend/verify-mysql.ps1 -CompactDatabase
Push-Location frontend
npm.cmd ci --ignore-scripts
npm.cmd run test:unit -- --maxWorkers=1 --no-file-parallelism
./node_modules/.bin/vue-tsc.cmd --noEmit
npm.cmd run build
Pop-Location
~~~

Inspect backend/target/mysql-verification.log and surefire-reports. Confirm the live tests actually ran. Use the full verified JAR and frontend/dist for the following stack. A focused -Tests run cannot establish full regression.

## Disposable deployment and monitoring

Follow the [deployment runbook](phase-8/deployment-runbook.md) for prerequisites and rollback. Check that project pki8verify and its volumes are unused. Stop if they belong to another session. The lab script creates credentials and a local TLS identity in PKI_FILES. Keep this shell open. Do not print its secret files. This workflow uses synthetic bootstrap. It cannot establish offline production trust.

~~~powershell
docker ps -a --filter label=com.docker.compose.project=pki8verify
docker volume ls --filter label=com.docker.compose.project=pki8verify
./deploy/fetch-updates.ps1
./deploy/fetch-lab.ps1
./deploy/new-lab.ps1
$lab = @('compose','-p','pki8verify','-f','deploy/compose.yml','-f','deploy/lab.yml')
docker @lab config --quiet
docker @lab build app proxy
docker @lab up -d --no-build --wait --wait-timeout 360
docker @lab ps
node deploy/exercise.mjs
node deploy/exercise.mjs --health
docker @lab exec -T prometheus promtool query instant http://127.0.0.1:9090 up
node deploy/dashboard.mjs
~~~

The exercise creates users, issues and **revokes** a synthetic leaf. Use it once per fresh lab. It connects to loopback 18443 with issuer.example.org SNI and a pinned lab TLS certificate. Operator calls use the lab client identity. Browser rendering additionally requires Chrome and playwright-core resolvable from backend/target/ui8/package.json. With those prerequisites run `node deploy/dashboard.mjs --render`. Grafana uses loopback port 13001. Allow several scrapes before inspecting rates.

If startup fails, check `docker @lab ps`, database readiness, migration history, token configuration and UTC before retrying. Review restricted logs locally. Compare GET /api/v1/system/health with authorized GET /api/v1/operations and Prometheus up. Distinguish a missing scrape, an empty counter and an open alert. Acknowledgement at POST /api/v1/operations/alerts/{id}/acknowledge records operator action only. Investigate stale CRLs, journal backlog, audit integrity and token availability before resuming issuance. Follow [operational runbooks](phase-7/operational-runbooks.md) and [alert policy](phase-7/alerting-policy.md).

When finished, confirm this is the same disposable project. Only then run `docker @lab down -v` to destroy those lab volumes. Verify removal and securely dispose of the specific temporary PKI_FILES directory and synthetic token material under local policy. Retain no credentials in screenshots or tickets.

## Separate offline ceremony and issuer initialization

Use the [controlled rollover procedure](phase-6/ca-rollover-ceremony.md). Rehearse on isolated Windows fixtures with `powershell.exe -NoProfile -File ./backend/verify-mysql.ps1 -Tests RolloverRecoveryTest -CompactDatabase`. Its synthetic signer exercises the ceremony boundary. Real root issuance belongs to the offline custodians. No online root signing endpoint is provided.

1. Authenticate the root certificate fingerprint independently, configure PKI_TRUSTED_ROOT_SHA256, verify the publication origin, turn off automatic bootstrap and confirm authorized PKCS#11 access. Keep root private material offline.
2. As a CA administrator without the auditor role POST /api/v1/ca/init with caName, subjectDn and an allowed algorithm such as RSA-3072. Record the returned CA ID. Retrieve GET /api/v1/issuers/{id}/csr. Preserve its digest and public key binding.
3. Offline, verify the CSR signature using `openssl req -in issuer.csr -verify -noout -text`. Independently approve subject, key, validity and constraints. Custodians return the signed path-length-zero CA certificate with required critical usages and public root. Compare DER fingerprints using `openssl x509 -in issuer.pem -noout -fingerprint -sha256` and the corresponding trusted root record.
4. POST /api/v1/ca/import-cert with caId, certificatePem and rootCertificatePem. A separate security officer without the auditor role activates via POST /api/v1/issuers/{id}/activate with fingerprint equal to the independently verified **issuer** SHA-256 digest in lowercase hex without separators. Check GET /api/v1/issuers for one active generation.
5. For rollover repeat with a fresh key. Keep RETIRING status endpoints available until dependencies expire. Verify both generations before retirement. Use [compromise response](phase-6/ca-compromise-response.md) for incidents. Never switch generations by editing database rows.

## Enrollment to relying-party verification

Use [the executable workflow](../deploy/exercise.mjs) for exact requests and HTTP assertions. Routes below are relative to /api/v1. POST auth/login uses username and password. Keep the returned access token in memory. Respect the role, ownership, approval and client-certificate boundaries.

|Actor|Action and data|Expected evidence|
|---|---|---|
|Applicant|Generate a CSR locally. POST enrollment/requests with csrPem, validityDays 30 and profileCode TLS_SERVER.|requestId. The applicant retains the private key.|
|RA operator|Verify identity and SAN entitlement. POST ra/requests/{id}/approve with comment. Use ra/requests/{id}/reject for rejection.|Recorded decision. Follow all required review stages.|
|Authorized issuer workflow|The lab RA calls POST ca/requests/{id}/issue with an empty JSON object after approval.|serialNumber. Investigate uncertain signing before retrying.|
|Relying party|GET certificates/{serial}/download?format=pem. POST validation/verify-cert with certificatePem, purpose TLS_SERVER and expectedDns matching the SAN. Signed-in UI path /validation.|Require valid=true, VALID and GOOD. An omitted expectedDns makes no hostname assertion. Treat INDETERMINATE as failure to establish trust.|
|Authorized administrator|POST certificates/{serial}/revoke with reason and justification. The exercise uses KEY_COMPROMISE only on a throwaway leaf.|Repeat the same verification and require INVALID and REVOKED. Check OCSP and published CRL separately.|

For a separate synthetic CSR run in a private working directory with OpenSSL on PATH. This example prompts for key protection. Submit only the CSR.

~~~text
openssl req -new -newkey rsa:2048 -subj /CN=sample.internal.corp -addext subjectAltName=DNS:sample.internal.corp -keyout sample.key -out sample.csr
openssl req -in sample.csr -verify -noout -text
~~~

For the exercise artifacts run the following from PKI_FILES with OpenSSL available. The script sends ocsp.req to POST /api/v1/ocsp as application/ocsp-request and saves the binary response. It obtains published.crl from GET /api/v1/crl/current. Later generations use /api/v1/issuers/{id}/crl/current and /api/v1/issuers/{id}/issuer.der. Check response signature, issuer, serial, status and freshness. The partial-chain command checks the issuer relationship. It cannot establish revocation or independent root trust.

~~~text
openssl verify -partial_chain -CAfile issuer.pem leaf.pem
openssl ocsp -issuer issuer.pem -cert leaf.pem -no_nonce -reqout ocsp.req
openssl ocsp -respin ocsp.res -issuer issuer.pem -cert leaf.pem -no_nonce -partial_chain -CAfile issuer.pem -verify_other issuer.pem
openssl crl -inform DER -in published.crl -CAfile issuer.pem -verify -noout -text
~~~

## Backup and recovery

Use [the Windows recovery runbook](phase-6/disaster-recovery-runbook.md) and [backup governance](phase-7/backup-governance.md). This utility is for fenced development data and closed SoftHSM stores. It is unsuitable for a running Compose volume or physical-device recovery.

Provision PKI_RECOVERY_ROOT with protected explicit ACLs, PKI_RECOVERY_USER and PKI_RECOVERY_PASSWORD for a separate custodian, PKI_MYSQL_PORT and PKI_MYSQL_BIN for loopback. Use approved absolute child paths under the secured root, separate 32-byte key files and a new vault. Fence all writers before asserting the switch. After backup obtain the independent current checkpoint witness before verify or restore. The following are separate controlled operations with operator-supplied variables.

~~~powershell
./backend/recovery.ps1 backup -Schema $source -Vault $vault -Store $closedTokenDirectory -DataKey $databaseKeyFile -TokenKey $tokenKeyFile -WritersFenced
./backend/recovery.ps1 verify -Schema $source -Vault $vault -Store $closedTokenDirectory -DataKey $databaseKeyFile -TokenKey $tokenKeyFile -Checkpoint $witness -WritersFenced -IndependentApproval
./backend/recovery.ps1 restore -Schema $target -Vault $vault -Store $newStore -DataKey $databaseKeyFile -TokenKey $tokenKeyFile -Checkpoint $witness -WritersFenced -IndependentApproval
~~~

Require a separate isolated target. Verify certificates, revocation state, CRL sequences, signing journal, token identity and audit checkpoints. Keep a mismatch restricted. Only after independent authorization and isolated SOFTHSM2_CONF, RECOVERY_PIN, RECOVERY_LIBRARY and RECOVERY_SLOT provisioning, follow the runbook release step with the authenticated root digest. The recovery release command controls the restored schema. It grants no software release approval.

Confirm the source ops_backup VERIFIED time and BACKUP_OVERDUE transitions in that same environment. Never fabricate metadata or suppress warnings. The outstanding deployed verification is REC-01 in the [register](SECURITY_MAINTENANCE_REGISTER.md).
