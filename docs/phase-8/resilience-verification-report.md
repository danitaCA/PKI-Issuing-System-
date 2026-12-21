# Failure verification

The Windows package on December 21 ran real MySQL, OpenSSL and SoftHSM against disposable schemas. Application clock times below are UTC.

- 10:49:44 two leaves issued. At 10:49:45 token logout caused readiness failure, HTTP 503 issuance without a new leaf, stale CRL refusal and unavailable OCSP. Forbidden acknowledgement returned 403. Authorized acknowledgement persisted. Reauthentication restored readiness and cleared the HSM alert. The successor CRL was published and verified.
- At 10:52:46 an altered independent seal blocked readiness and CRL signing. Restoring the authentic seal restored readiness. The recovery drill also rejects an altered encrypted archive. The interop drill validates the chain with Java and OpenSSL, verifies signed GOOD then REVOKED and restarts with persisted status. These are functional scenarios, not physical facility loss.
- The separate LocalWorkload run acquired all 15 connections, required a transient connection timeout, released them and verified a fresh signed REVOKED answer. Elapsed time including acquisition and recovery was 3401 ms. The service polls at one second in this test. During a mixed batch OCSP read a distinct still-good certificate while four others were revoked. The target leaf was checked after revocation. This does not cover every same-serial race.
- DeploymentTest blocks three simultaneous issuer admissions and verifies that the fourth cannot enter the method. The failure path releases permits. Database transaction isolation, journal reservations, independent seal checks and token binding remain unchanged. No generic retry wrapper was introduced. CRL scheduling retains its existing bounded backoff. OCSP capacity refusal goes through TRY_LATER. A saturated workflow gate is distinct from native device-session exhaustion.

## Container dependency exercises

The first lab ran against a separate SoftHSM token. With Prometheus stopped, enrollment, approval, signing, OpenSSL verification, revocation, signed REVOKED and CRL publication all continued. The collector resumed and observed the accumulated operations. See monitoring-verification.md.

At 11:46:06Z on December 21 readiness returned 200. Pausing only the lab MySQL container caused both readiness and CRL retrieval to return 503 at the 11:46:57Z check. The database was unpaused in a finally block. A Docker API 500 interrupted the first recovery check. CRL publication subsequently succeeded, but the operations sample remained stale. At 12:03:18Z the authorized endpoint showed open DATABASE_UNAVAILABLE and JOB_FAILED alerts. The sampler thread was idle in the executor queue. Inspection found a reproducible admission leak if cancellation preempted dispatch. Moving the release outside FutureTask.run makes it execute even when collection never starts. A deterministic test queues a sample behind a latch, cancels it before dispatch and proves the next sample executes. This preserves the limit of one actual probe. The lab now also bounds JDBC connection and socket waits.

## Patched replay

On the clean patched deployment, at 12:54:21 UTC readiness was 200. After the same MySQL-only pause, at 12:55:06 both readiness and CRL retrieval returned 503. The test resumed MySQL in a finally block. At 12:55:44 readiness was 200 again, followed by an authorized sample showing HEALTHY database and RESOLVED database and job alerts. SAMPLER_FAILED was still within the alert window and BACKUP_OVERDUE was open because the disposable setup had no backup. Ready and degraded can coexist. The observation window includes polling and cannot establish an exact recovery time or SLA.

## Remaining drills

The post-recovery workflow verified an additional issuance, signed GOOD, revocation, signed REVOKED and automatic CRL inclusion. The native script ran with explicit TLS validation for this check. One earlier health-only request inherited the host's disabled Node TLS setting. The script now pins certificate checking explicitly.

A killed MySQL process, isolated slow-query injection, scheduler suspension, unavailable backup storage, disappearing custody mount, vendor session exhaustion and interrupted activation at each durable boundary still require separate fault injection. Stale or tampered evidence, pool timeouts, restart reconciliation and token logout are partial evidence only. Monitor native calls separately since Java socket timeouts cannot interrupt a blocked PKCS#11 driver. Treat a hung signer as unavailable. Quiesce, reconcile its journal and externally observed serials and only then authorize recovery.
