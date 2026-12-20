# Rollover and recovery interoperability

Run `.\backend\verify-mysql.ps1` from the project root on the Windows verification host. For the single scenario use `-Tests RolloverRecoveryTest`. The runner selects local MySQL 8.0, Java 21 and the Git for Windows OpenSSL executable. Individual runs replace target logs. The excerpts below are captured commands and selected output from the full verification run on 20 December 2026. Ports are ephemeral.

## Original single-generation regression

The test checks the initial certificate, OCSP before and after revocation, the published CRL and the expected validation failure. OpenSSL error 23 is the expected rejection of a revoked leaf. Java PKIX also returned REVOKED with CRL preference and no fallback.

~~~text
openssl verify -CAfile root.pem -untrusted issuer.pem leaf.pem
leaf.pem: OK
exit=0
openssl x509 -in leaf.pem -noout -ext authorityInfoAccess,crlDistributionPoints,authorityKeyIdentifier,subjectKeyIdentifier
exit=0
openssl ocsp -issuer issuer.pem -cert leaf.pem -no_nonce -url http://127.0.0.1:40897/api/v1/ocsp -CAfile root.pem -verify_other issuer.pem -validity_period 30
Response verify OK
leaf.pem: good
exit=0
openssl crl -inform DER -in issuer.crl -CAfile issuer.pem -verify -out crl.pem
verify OK
exit=0
openssl ocsp -issuer issuer.pem -cert leaf.pem -no_nonce -url http://127.0.0.1:40897/api/v1/ocsp -CAfile root.pem -verify_other issuer.pem -validity_period 30
Response verify OK
leaf.pem: revoked
exit=0
openssl verify -CAfile root.pem -untrusted issuer.pem -crl_check -CRLfile crl.pem leaf.pem
error 23 at 0 depth lookup: certificate revoked
exit=2
openssl ocsp -issuer issuer.pem -cert leaf.pem -no_nonce -url http://127.0.0.1:40920/api/v1/ocsp -CAfile root.pem -verify_other issuer.pem -validity_period 30
Response verify OK
leaf.pem: revoked
exit=0
~~~

## Rollover

RolloverRecoveryTest initializes an isolated SoftHSM file store in a temporary directory. A separate JVM hosts the issuing application. The parent holds the temporary test root key only in memory, verifies proof of possession and signs each subordinate CSR. The first child stops with the second CSR pending. The next process exports that CSR again and compares it byte for byte before import, approval and cutover.

~~~text
openssl verify -CAfile root.pem -untrusted issuer1.pem leaf1.pem
leaf1.pem: OK
exit=0
openssl verify -CAfile root.pem -untrusted issuer2.pem leaf2.pem
leaf2.pem: OK
exit=0
openssl ocsp -issuer issuer1.pem -cert leaf1.pem -no_nonce -url http://127.0.0.1:27294/api/v1/ocsp -CAfile root.pem -verify_other issuer1.pem -validity_period 30
Response verify OK
leaf1.pem: revoked
exit=0
openssl ocsp -issuer issuer2.pem -cert leaf2.pem -no_nonce -url http://127.0.0.1:27294/api/v1/ocsp -CAfile root.pem -verify_other issuer2.pem -validity_period 30
Response verify OK
leaf2.pem: revoked
exit=0
~~~

The Java assertions validate each leaf and its original subordinate against the independent root using CertPathValidator PKIX with revocation disabled for the path check. Separate assertions verify both signed CRLs, inclusion of the matching serial, exclusion of the other serial and equality of legacy and first-generation CRL bytes. OCSP requests used the shared HTTP endpoint with distinct CertID issuer hashes.

## Isolated recovery

The source process exits before the snapshot. The drill restores into pki_restore and a separate token directory. The target gate refuses startup, rejects a deliberately rolled-back sequence and permits release only after the original value is restored and offline checks pass. Both keys sign fresh challenges. The post-recovery process repeats path, CRL and OCSP checks, advances the successor CRL to 2 and issues leaf 3. The compromised-key checks occur last on the restored copy.

~~~text
openssl ocsp -issuer issuer1.pem -cert leaf1.pem -no_nonce -url http://127.0.0.1:9704/api/v1/ocsp -CAfile root.pem -verify_other issuer1.pem -validity_period 30
Response verify OK
leaf1.pem: revoked
exit=0
openssl ocsp -issuer issuer2.pem -cert leaf2.pem -no_nonce -url http://127.0.0.1:9704/api/v1/ocsp -CAfile root.pem -verify_other issuer2.pem -validity_period 30
Response verify OK
leaf2.pem: revoked
exit=0
openssl verify -CAfile root.pem -untrusted issuer2.pem leaf3.pem
leaf3.pem: OK
exit=0
~~~

Measured recovery interval in this run was **35,377 ms**. The timer starts before successful archive restoration and ends after the recovered service exits, including the counter rejection, release, signatures, new issuance and simulated compromise. Earlier targeted measurement was 36,321 ms. No expected certificate, revocation, journal or CRL record was lost from the snapshot. The backup completion event remained on the source. There were no subsequent source-side business writes. The drill excludes operator approval time, disaster detection, offsite transfer, procurement, DNS cutover, secret rotation and production load.
