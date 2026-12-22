# December 22 comparison

[Raw aggregate rows](benchmark-8.1.csv) include all completed batches, including failed attempts. The three columns use the same profiled HTTP steps before scale testing. Throughput is successful completions per second. Latencies are nearest-rank ms including client signature checks for OCSP.

|Measurement|base82|after82|repeat82|
|---|---:|---:|---:|
|Sequential approved issuance, 6|6.17|3.50|6.80|
|Three-worker burst, 5|10.02|1.96|11.97|
|GOOD OCSP, four workers, 60|96.52|98.98|106.52|
|GOOD p95 / p99|48.47 / 64.86|47.04 / 56.04|56.36 / 61.05|
|REVOKED, four workers, 120|111.00|119.50|120.59|
|REVOKED p95 / p99|45.90 / 54.38|39.15 / 45.85|38.01 / 64.33|
|One revoke through OCSP and CRL|751.44|751.89|420.62|
|Four additional CRL observations p50 / p95|1059 / 1223|1033 / 1217|1067 / 1301|

With four samples p99 and maximum equal p95. Publication includes the revoke request, scheduled refresh, 100 ms polling and local verification. These are local observations only. The slow first candidate had a 2,276 ms burst tail. Variation exceeds most differences. The repeat improves burst throughput and worsens GOOD p95 relative to baseline. There is no reliable end-to-end speedup or capacity pass.

The uninstrumented December 21 baseline completed at 7.77 sequential and 10.01 burst with GOOD p95 53.35. A second attempt stopped at the memory floor after 2.69 sequential and 4.45 burst. Other low-memory attempts were incomplete and excluded from comparison. Phase 8 reported 8.17 and 9.91 with GOOD p95 64.62. Host load and startup varied.

Run backend/benchmark.ps1 -Profile -Scale -SustainSeconds 30 from a fresh Windows PowerShell shell per candidate. Use JDK 21.0.12.1, four JVM processors, Serial GC, 384 MiB maximum, Maven launcher 160 MiB with tiered compilation capped at level 1, MySQL 8.0.45 default test settings, 15 pool connections and disposable SoftHSM. Do not select CompactDatabase for comparisons. Preserve the 512 MiB floor. To recreate the original implementation use c248ea7 with the timing probes and same test harness, excluding the join-fetch and issuer reuse changes. The extra 60 approvals and issues run after all comparative traffic. The baseline stopped at the initial invalid temporary table definition. The first candidate stopped when the independent custody fixture preceded extra issuance. Neither failure invalidated earlier HTTP observations. See [profiling](performance-profiling-report.md).
