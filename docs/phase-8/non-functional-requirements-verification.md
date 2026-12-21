# Acceptance matrix

Sources are Phase 1 SRS §7, 10-nonfunctional-requirements and the traceability matrix. See performance-benchmark-report for boundaries.

|Criterion|Disposition|Evidence or missing condition|
|---|---|---|
|Development ≥10 approved issues/s|Not achieved|Final sample 8.17/s sequential and 9.91/s burst. Shared host differs from the reference 4-core 8 GB setup.|
|Production ≥50/s|Requires production infrastructure|Repeat on the chosen physical HSM and full custody path.|
|OCSP p95 ≤25 and p99 ≤50 ms at 500/s|Not achieved in local profile|Four GOOD clients on the patched build reached 109.26/s at 64.62 and 71.00 ms including client checks. Sustained 500/s remains unmeasured.|
|Validation HTTP p95 ≤50 and p99 ≤100 ms at concurrency 100|Not measured|Java PKIX functional verification and metadata reads do not exercise the specified validation API.|
|CRUD p95 ≤100 ms at 50 clients|Not measured|Only low concurrency samples.|
|CRL ≤10 seconds at 100k entries and CSR parsing p95 ≤20 ms|Not measured|Largest CRL had 12 entries. Submission includes persistence.|
|99.9% availability|Requires production infrastructure|SRS specifies business hours. Define calendar, measurement interval and eligible successful requests before tracking.|
|RPO ≤1 hour|Not measured|Need latest independently verified recoverable transaction against failure time, including HSM and audit continuity.|
|RTO ≤4 hours|Not measured|Time from total outage through restored, validated service including operator approval and custody reconciliation.|
