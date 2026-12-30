# Targeted verification · Phase 9.1

Scope is defensive regression on synthetic fixtures. No independent offensive assessment or ZAP run was performed. This leaves the requested adversarial work open.

|Control|Reproduction and evidence|Remaining gap|
|---|---|---|
|Certificate handling|In backend after test compilation, mvn -o -Dtest=CertificateValidationTest -Djacoco.skip=true surefire:test. Five passed, zero failures, errors or skips in unit91.log.|Policy fixtures include missing trust, empty issuer set, repository failure, time bounds, EKU, DNS, size and encoding. Unknown algorithm uses a mock. Independent chain and signature cases need separate evidence.|
|Revocation|LiveInteropTest pairs the verification API with existing OpenSSL and Java PKIX checks. First attempt failed before test assertions during Flyway startup.|Do not infer a GOOD or REVOKED result from successful compilation.|
|Backup and rollover|RolloverRecoveryTest requires an actual verified backup and a separate restored database. First attempt failed waiting for a CSR.|No recovery credit for that attempt.|
|UI|From frontend run npm run test:unit with serial workers. validation.spec.ts covers UI behavior.|Component tests cannot establish end-to-end enforcement.|

Outstanding independent review includes authentication and session handling, role and object authorization, approval separation, signing and rollover controls, status freshness and issuer binding, input processing, injection and browser rendering, filesystem and forwarding boundaries, disclosure, throttling and resource limits. Require an authorized independent report, owner disposition and regression evidence for confirmed defects. No inference of absence from untested paths.

## December 30 retry

LiveInteropTest passed in 48.33 seconds in the first full run. This covers the issued leaf, DNS mismatch, input limit, CA misuse and revoked leaf with live PKCS#11 and the existing OpenSSL and Java checks. A later signature rejection assertion requires a separate run.

LiveInteropTest passed again in 55.47 seconds with the added damaged-signature fixture. The endpoint returned UNTRUSTED_PATH.
