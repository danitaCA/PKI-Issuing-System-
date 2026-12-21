# Measured HTTP workload

Run PowerShell in a fresh process with JDK 21, Maven, Windows SoftHSM2 and MySQL 8 installed as in backend/benchmark.ps1 and verify-mysql.ps1.

    powershell -NoProfile -File backend/benchmark.ps1

The launcher creates a new local token, random PIN and disposable MySQL schemas. Inspect target/mysql-verification.log before another Maven run. Treat both printed temporary directories as sensitive and remove after shutdown. This workload is explicitly selected separately from *Test. A nonzero exit, memory abort or failed assertion invalidates the batch. A first run at 768 MiB stopped after login at the 512 MiB free-memory floor. Keep that floor even on shared hosts.

To add four timed subsequent revocations and repeated batches of 100 verified OCSP responses for a bounded interval, pass -SustainSeconds 30 to the launcher. A batch already in progress can complete after the interval ends. Publication here starts at revocation submission and ends at verified CRL inclusion. The separate propagation sample includes OCSP verification too.

## Final patched build on December 21

The [sanitized batch data](benchmark.csv) covers 12:47:45–12:49:09 UTC. Same host, versions of Java and MySQL, heap and pool as below. Startup took 47.574 s. The first extended attempt was invalidated by an overly specific test assumption that no scheduler could hold a connection when filling the pool. The corrected version checks for a bounded transient timeout during acquisition and requires a populated pool, followed by signed REVOKED after release. Recovery including acquisition took 9271 ms.

|Operation|Successful rate/s|p50 ms|p95 ms|p99 ms|max ms|
|---|---:|---:|---:|---:|---:|
|Sequential issue|8.17|107.37|161.67|161.67|161.67|
|Three-client burst|9.91|188.13|347.94|347.94|347.94|
|GOOD, four clients|109.26|33.11|64.62|71.00|71.00|
|REVOKED, four clients|95.25|38.13|62.74|73.75|75.13|
|Scheduled CRL inclusion, four separate revocations|0.12|8498.55|16026.41|16026.41|16026.41|

A separate observation including signed OCSP and CRL verification took 666.94 ms. The four subsequent publication checks measured CRL inclusion alone. The 16.03 s maximum despite a one-second poll warrants further scheduler, disk and host-stall profiling. No cause was isolated. Small samples make the p95 and p99 equal the maximum. No inference about external cache propagation.

Two clients completed 4100 verified REVOKED responses across 41 consecutive batches in about 30.21 wall seconds including between-batch overhead (135.7/s, zero errors). Batch p95 ranged from 10.83 to 60.69 ms, with a worst observed request of 289.61 ms. Do not average batch percentiles into a global p95. The run did not exercise 500 arrivals/s. Across the whole run 4431 token signatures totaled 11.23605 s (mean 2.54 ms). GC recorded 38 young collections taking 604 ms and five full collections taking 813 ms. Ten-row lookup remained 12 versus 1 statements. Full timing and resources for each operation are in the CSV. CPU uses four JVM-visible cores as denominator and may exceed 100% for short intervals on this eight-logical-CPU host.

## Successful run on December 20, 2026

Windows 11 Pro, i7-8665U, eight logical CPUs and 15.8 GiB visible memory. Java 21.0.12.1+1-LTS, four visible processors, Serial GC, Xmx384m (371 MiB effective). MySQL 8.0.45, 64 MiB buffer pool and 15 Hikari connections. SunPKCS11 with real SoftHSM2 file objects, no mock. One issuer, 12 distinct RSA-2048 leaf requests, one pending renewal, 12 revocations. No physical device. Bootstrap to ready fixture server took 40.928 s including migrations. The test profile does not require custody during issuance. Audit verification was separately measured against a freshly sealed prefix.

Selected lines from the successful Maven package between 19:04:14Z and 19:04:26Z. All measured batches had zero errors. Closed loop, so achieved arrivals equal successful completions per wall second. Times are nearest-rank milliseconds. CPU is process CPU divided by four available cores. Heap is used MiB at batch end. Peak active and pending connections sampled after each request miss short spikes. GC totals over the JVM lifetime were 17 young collections (320 ms) and four full (388 ms).

|Operation|Workers|n|Seconds|OK/s|p50|p95|p99|max|CPU %|Heap|Peak active|
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
|Login|1|3|1.761|1.70|307.23|1149.76|1149.76|1149.76|15.3|61|0|
|Warm submit to issue|1|1|.439|2.28|438.34|438.34|438.34|438.34|6.2|71|0|
|Submit|3|11|.204|53.98|51.29|52.14|52.14|52.14|15.3|79|0|
|RA approval|2|11|.270|40.75|39.96|58.11|58.11|58.11|8.7|85|0|
|Issue approved|1|6|.650|9.23|103.21|147.80|147.80|147.80|8.4|94|0|
|Burst issue|3|5|.519|9.64|303.73|375.16|375.16|375.16|8.3|101|3|
|Metadata|2|20|.287|69.72|24.67|39.26|41.63|41.63|30|112|1|
|Download|2|20|.147|136.07|12.66|21.63|22.13|22.13|42.5|117|1|
|Page|2|12|.256|46.96|30.52|79.25|79.25|79.25|22.9|64|0|
|Renew submission|1|1|.146|6.87|144.75|144.75|144.75|144.75|8|65|0|
|GOOD|1|60|1.167|51.39|17.48|29.06|34.34|34.34|15.7|88|1|
|GOOD|2|60|.540|111.08|17.42|22.95|23.68|23.68|18.1|109|1|
|GOOD|4|60|.489|122.65|30.09|45.00|51.76|51.76|17.6|63|3|
|Mixed revoke and GOOD|4|8|.114|70.17|27.90|75.85|75.85|75.85|6.9|69|2|
|CRL 4 entries|1|2|.047|42.78|22.97|23.20|23.20|23.20|0|70|0|
|Revoke|2|7|.145|48.16|38.81|42.88|42.88|42.88|10.8|74|0|
|Propagation|1|1|.772|1.29|771.56|771.56|771.56|771.56|3|77|0|
|CRL 12 entries|2|4|.085|46.79|31.37|53.23|53.23|53.23|4.6|79|1|
|REVOKED|4|120|.928|129.28|29.83|37.30|52.05|53.63|22.3|119|4|
|Verify seal|1|10|.030|335.82|2.89|3.40|3.40|3.40|0|123|0|

Loopback HTTP includes response processing. OCSP includes BC signature, CertID and status verification. CRL generation and seal verification are direct Spring service and custody calls. Timings exclude CSR generation. One warm lifecycle and one initial OCSP call precede their batches. Login includes cold start. Mean measured token signature time was 2.55 ms over 327 operations totaling 0.8323928 s, including other signed objects. These short batches cannot establish tail guarantees. Propagation runs from revocation submission through signed REVOKED and verified CRL membership polled every 100 ms, with a one-second scheduler. Its single observation yields identical sample percentiles and supplies no distribution or external cache bound.
