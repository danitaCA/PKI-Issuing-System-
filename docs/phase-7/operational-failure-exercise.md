# Controlled operational failure exercise

20 December 2026 · local Java 21, MySQL 8, SoftHSM 2, JDK PKCS#11 and Git for Windows OpenSSL. The exercise ran within the full package suite and separately with the targeted migration checks. From the repository root:

~~~powershell
.\backend\verify-mysql.ps1 -Tests 'RolloverRecoveryTest,MySqlMigrationAndPersistenceIntegrationTest'
.\backend\verify-mysql.ps1
~~~

The fixture provisions a fresh, loopback-only database server, disposable pki_roll and pki_restore schemas, separate recovery credentials, a new SoftHSM file store and independent temporary audit location. The offline test root remains in a separate JVM from the issuing service. Only the temporary test adapter logs out. No original development partition, application schema, production issuer or deployed trust store is modified by the outage exercise.

## Observed events

Selected unmodified lines from the first full package run. UTC timestamps come from the exercise itself. Target logs are overwritten by subsequent runs.

~~~text
leaf2.pem: OK
2026-12-20T18:21:24.206630300Z DRILL issuance ready, two leaves issued, revoked successor pending publication
2026-12-20T18:21:24.854995400Z DRILL token logged out, ready=false, issue HTTP 503, no new leaf, CRL failure, stale CRL, OCSP unavailable, forbidden ack 403, officer ack retained
2026-12-20T18:21:25.015481800Z DRILL same token authenticated, readiness restored, HSM alert resolved
2026-12-20T18:21:25.139919700Z DRILL successor CRL published and verified
Response verify OK
leaf1.pem: revoked
Response verify OK
leaf2.pem: revoked
2026-12-20T18:21:26.725282500Z DRILL altered AES-GCM archive rejected, source inventory INVALID
Response verify OK
leaf1.pem: revoked
Response verify OK
leaf2.pem: revoked
leaf3.pem: OK
2026-12-20T18:21:53.771900700Z DRILL independent seal modified, readiness and CRL signing blocked, original authenticated seal restored, ready=true
~~~

1. Issue and validate leaves under both authorities. Confirm readiness and two persisted leaves. Prepare a third approved request. Leave the successor revocation temporarily unpublished.
2. Log out the actual test PKCS#11 provider without replacing it. Refresh the monitor. Readiness fails and the signing route returns 503. Confirm the certificate count stays at two. Force publication, verify failure and observe CRL_STALE, CRL_PUBLICATION and OCSP_FAILURE. The test checks local responder eligibility while logged out. Signed network requests are checked after recovery.
3. Repeat sampling and verify only one HSM alert. Reject end-entity acknowledgement with 403. The officer acknowledges. The acknowledged state remains while unavailable. Reinitialize the same token and verify readiness and HSM alert resolution. The drill sets cooldown to zero to test transitions deterministically.
4. Publish and cryptographically verify the successor CRL. Check legacy and scoped CRLs and inspect signed OpenSSL OCSP results for both generations. Verify the successor leaf chain.
5. Close the application and back up the isolated store. Test wrong witness, swapped key references and changed ciphertext. Confirm the inventory records INVALID. Restore the authentic bytes, verify again and recover onto the isolated target. Reject restricted startup and counter rollback. Resume only after key challenges and state verification.
6. Issue another leaf on the restored service. Seal the audit history, modify the isolated seal and verify readiness fails and CRL generation is refused. Restore the authentic seal. Confirm the same historical digest and readiness. The separate Phase 6 compromise assertion runs afterwards on the disposable target only.

These are actual controlled failures. Token logout does not model physical damage. CRL_STALE in the exercise comes from pending revocation coverage. Expiration is checked separately with a controlled clock. The database outage unit test injects a failed JDBC call. No production database was deliberately interrupted. Restored readiness means the signing checks passed. It does not mean that unrelated warning windows, backup policy or every previously recorded alert have cleared.
