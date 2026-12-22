# Capacity and publication evidence

The repeat run passed LocalWorkload separately from the regression suite. Closed-loop, loopback HTTP, two workers checking revoked status, 47 batches of 100 in 30.334 summed batch seconds, 4,700 successes and zero request errors, about 155/s. Baseline was 4,600 in 30.213 s, about 152/s. This excludes inter-batch gaps and cannot model queue growth under a fixed offered rate. Worst repeat batch p95 was 25.14 ms, p99 248.09 ms and maximum 248.24 ms. These are maxima of batch measures. No pooled percentiles were estimated.

Peak samples during the repeat sustained section were 44.8% normalized JVM CPU, 130 MiB heap, two active connections and zero pending. Sampling occurs after calls and can miss short waits. JVM counters through the pre-scale section showed 40 young collections in 559 ms and five full collections in 678 ms. Deliberate pool exhaustion timed out and a subsequent signed REVOKED check succeeded within 3,411 ms including timeout. Two-worker UNKNOWN returned 40 verified responses at 187.59/s with p95 14.49 ms. GOOD and REVOKED results appear in [the comparison](before-after-benchmark-report.md).

The extra 60 unique CSRs used two approval workers and three issuance workers. All 60 approvals and 60 issues succeeded. Issuance alone took 3.169 s at 18.94/s with p50 147.42, p95 217.27 and p99/max 298.13 ms. Prior fixture failure remains in the CSV. The test does not cover a full shift, 30 minutes, sustained production issuance, simultaneous issuance and revocation across nodes, device session saturation, historical issuer load or a database outage under continuous traffic. Short tests reflect this shared 16 GB host, earlier memory aborts and short-lived authentication. Repeat on reserved infrastructure with session renewal and an independent load driver before sign-off.

## Synthetic CRLs

|Entries|Total ms|Read and populate ms|Build and sign ms|Verify, encode, audit and persist ms|DER bytes|
|---:|---:|---:|---:|---:|---:|
|100|41.47|2.53|12.96|21.16|3,928|
|1,000|172.25|8.92|75.71|83.25|35,401|
|10,000|1,162.16|85.49|747.06|312.38|350,404|

Stage estimates come from differences of rounded cumulative totals across successive single calls. The signing column includes ASN.1 construction and provider access. Total includes additional selection and locking. One observation per size, no extrapolation. A connection-local temporary table shadows revocations only for the isolated test transaction. Fixture inserts are outside timing. Signature, issuer, exact membership, count and increasing numbers were asserted. Rollback keeps synthetic artifacts out of committed publication. This measures database writes inside the transaction, excluding commit, network distribution and relying-party refresh. The live small-set publication measurements are separate.
