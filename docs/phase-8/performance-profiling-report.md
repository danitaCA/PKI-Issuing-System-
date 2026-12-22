# Profiling and decisions

On December 22 we measured the existing HTTP workload with opt-in, monotonic stage counters. Each value below is an arithmetic mean in ms. Issuance covers 12 requests including warm-up. OCSP includes GOOD, REVOKED and UNKNOWN, heavily weighted towards repeated revoked queries. Timings are wall time and can include scheduling delays. They are neither CPU costs nor tail estimates.

|Stage|Baseline|First candidate|
|---|---:|---:|
|User, request, existing certificate|9.84|12.08|
|Approval, policy, CSR, CA selection|9.45|7.50|
|Issuer lock, key availability, history, journal lookup|37.20|32.99|
|Serial and collision probes|7.14|6.49|
|Attempt insert and flush|5.05|4.48|
|Reserve journal plus SIGNING flush|20.72|116.37|
|Build and encode|9.76|10.83|
|Extension preparation within build|2.04|1.59|
|Signer setup through conversion within build|5.81|5.07|
|Record signature and flush|28.79|105.97|
|Persistence and state changes before commit|8.77|7.11|
|OCSP request decoding|0.044|0.045|
|Issuer search and match|1.783|1.940|
|Issuer lock and clock|1.355|1.464|
|Issuer validation and recheck|0.166|0.061|
|Status query and any leaf checks|0.760|0.768|
|Response construction and signing|4.436|4.721|
|Signature verification and freshness|0.268|0.289|

The largest candidate delays occurred around the durable journal boundaries. The measurements cannot isolate fsync, scheduling or pool wait. Keep the independent reservation, signature record, uniqueness checks, row lock, flushes and recovery semantics. Do not combine writes or enlarge pools without device and database traces. Aggregate HSM timers across operations measured 11.98 s for 4,971 baseline calls and 12.00 s for 4,671 candidate calls. These overlap the stages above. HTTP includes routing, authentication, authorization, audit, transaction commit, network and client verification omitted from some internal spans. Direct PKCS#11 session wait, independent audit latency inside requests and commit-only times remain unresolved.

Issuance loads mandatory requester and profile with the existing join query and reuses the validated issuer for the authority key identifier. The combined lookup and policy figures do not establish a net gain. MySQL EXPLAIN ANALYZE on the small baseline resolved serial, revocation join and journal probes before execution, read 12 revocations in about 0.015 ms and used indexed enrollment and expiry access. No schema change justified.

OCSP reuses the request array, digest provider and matched certificate and holder only within one request. Recheck validity, authorization, issuer match, authoritative revocation data and signature every time. Keep serializing with revocation under the existing lock. Reject extensions including nonce as before. No response cache or pre-generation, so no stale GOOD invalidation window was introduced. The smaller validation stage is a fraction of the total. Larger changes require representative HSM and cross-instance contention measurements.
