# Deployment and rollback

Phase 9 restricts these steps to isolated engineering verification. Review the [release decision](../phase-9/release-acceptance-decision.md) first. Use a clean disposable account and verify unused ports, fresh tokens and a unique project namespace.


## Disposable verification only

Use PowerShell, JDK 21, Maven, Node 24.15 or newer compatible release, npm, Git OpenSSL, Docker Desktop Linux amd64 and Compose with BuildKit. Reserve memory and disk for images and avoid running the benchmark during builds. Use a clean checkout and a fresh shell. Verify Windows SoftHSM test slot 1 and MySQL prerequisites in README first. Stop on any command failure. Keep all temporary secrets in a private, non-synchronized directory. Never point the lab at existing schemas.

    & powershell.exe -NoProfile -File ./backend/verify-mysql.ps1
    cd frontend
    npm.cmd ci --ignore-scripts
    npm.cmd run test:unit
    ./node_modules/.bin/vue-tsc.cmd --noEmit
    npm.cmd run build
    cd ..
    ./deploy/fetch-updates.ps1
    ./deploy/fetch-lab.ps1
    ./deploy/new-lab.ps1
    docker compose -p pki8verify -f deploy/compose.yml -f deploy/lab.yml config --quiet
    docker compose -p pki8verify -f deploy/compose.yml -f deploy/lab.yml up -d --build db app proxy prometheus
    docker compose -p pki8verify -f deploy/compose.yml -f deploy/lab.yml up -d grafana
    docker compose -p pki8verify -f deploy/compose.yml -f deploy/lab.yml ps
    node deploy/exercise.mjs
    node deploy/exercise.mjs --health
    node deploy/dashboard.mjs
    docker compose -p pki8verify -f deploy/compose.yml -f deploy/lab.yml exec -T prometheus promtool query instant http://127.0.0.1:9090 up

The exercise uses loopback 18443 with issuer.example.org for SNI, an ephemeral operator credential, random test users and a throwaway CSR. It writes sensitive test material inside PKI_FILES. Use fresh services for each run. No externally issued credentials belong there. The lab creates an isolated test hierarchy. It is unsuitable for an offline-root acceptance ceremony. Inspect readiness separately from liveness, check scheduler and custody alerts, query rates after two scrapes, and inspect the Issuing authority operations dashboard via localhost port 13001. If the APK mirror rotates, revalidate the set of signed packages before updating version pins. Never disable signature verification.

After the exercise, remove only this disposable project with the same Compose arguments followed by down -v. Confirm shutdown and securely dispose of the specific printed lab, MySQL and token directories. A stopped app loses its tmpfs token. Recreate the entire disposable lab together.

## Production gate

1. Approve network paths to the independent database and HSM. Keep the edge on loopback until the external TLS ingress is validated. Secure host time, DNS, firewalls, storage, vendor module dependencies and MySQL trust roots.
2. Provision a restricted PKI_FILES directory with tls.crt, tls.key, operator.crt, grafana_password, scrape_token, checkpoint (32 raw bytes), custody/ and vendor/pkcs11.so. Restrict access for the actual container UIDs. Mount no root keys. Supply config/ files named PKI_DB_URL (jdbc:mysql://db.example.org:3306/pki?sslMode=VERIFY_IDENTITY), DB_USER, DB_PASSWORD, JWT_SECRET, SOFTHSM2_PIN (legacy property for the vendor PIN), SOFTHSM2_SLOT_INDEX, CORS_ALLOWED_ORIGINS, PKI_PUBLICATION_ORIGIN, PKI_TRUSTED_ROOT_SHA256, PKI_SYSTEM_ID, PKI_AUDIT_MIN_SEQUENCE and PKI_SCRAPE_TOKEN. Synchronize that token with scrape_token. Use a secret manager, random high entropy values and an approved rotation window. Reject demo credentials or development profiles.
3. Use a separate authorized migration identity for fresh V1–V9 or validated upgrade. Verify checksums, indexes, privileges and backup restorability before application start. Disable runtime migration if using a separate release job. Independently inspect and seal the validated initial state using Phase 7 custody procedures before production startup. Never baseline unverified history. Provision real privileged identities through approved administration, with bootstrap disabled.
4. Follow Phase 6 ca-rollover-ceremony and disaster-recovery-runbook. Verify offline root fingerprint independently, issue only the subordinate CSR at the offline ceremony, verify path, key binding and validity, then obtain a separate activation approval. Verify an authenticated backup and its external inventory. Test restores in quarantine.
5. Use compose.yml with production.yml only. Validate config --quiet, then build and start. Keep issuance isolated until the production checklist passes. Check readiness, TLS identity, issuer chain, OCSP response signatures, independent Java PKIX and OpenSSL verification, CRL freshness and the monitoring failure path. Never run the disposable exercise against production.

## Rollback

Stop new requests and drain workers. Preserve immutable evidence, journals and current database state. Binary rollback is allowed only when the previous signed artifact supports the live schema, credential policies and custody format. Verify the artifact digest and run read-only reconciliation before resuming. Never reverse a migration automatically. For uncertain signatures, issuer activation, suspected compromise or data divergence keep issuance closed, compare all serial reservations and signed bytes, highest CRL per issuer, revocations, activation history, HSM bindings, journal and independently held sequence and digest. Reconcile external publication and audit evidence under dual control. Use forward repair or a verified quarantined restore with replay of subsequent authoritative changes. A snapshot alone cannot authorize replacing live state. Restore publication and issue only after independent sign-off.
