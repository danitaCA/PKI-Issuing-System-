# Test reliability · December 30, 2026

|Attempt|Outcome|
|---|---|
|Phase 9 historical|Vue completed 28 before a worker startup timeout and 30 on retry. Maven recorded 153 passes and a forced exit after 30 seconds at shutdown.|
|Phase 9.1 initial frontend|Two serial runs each passed 32 in eight files. Typecheck and build exited zero.|
|Focused backend on December 29|Two tests, zero passes, one failure, one error, zero skips. LiveInteropTest failed during startup with a MySQL socket connection timeout. RolloverRecoveryTest failed waiting for the child CSR. Total Maven duration 47 min 09 s.|
|Standalone service tests|Five passed, zero failed, errored or skipped. Offline Surefire took 21 min 03 s.|
|After npm update|Two serial runs each passed 32 in eight files with no failures, errors, skips or timeouts. Production build including vue-tsc passed. JS DOM creation accounted for 36.13 s and 15.43 s respectively.|

Use npm run test:unit -- --maxWorkers=1 --no-file-parallelism from frontend. This reduces concurrent startup pressure while retaining file isolation. No timeout thresholds changed. Repeated passes use the same cases.

The backend retry uses backend/verify-mysql.ps1 -CompactDatabase with isolated MySQL and SoftHSM. This disables MySQL performance schema and limits connections to 48. No database or token mocks replace the live tests. LiveInteropTest passed on retry in 48.33 seconds. Its Java HTTP client now closes after each test. Application contexts close through try-with-resources, the rollover harness terminates a surviving child in finally and the database harness requests shutdown. The recovery test scopes its executor. Hikari, provider sessions, scheduler threads and child process termination still need observation on a reproducible shutdown failure.

Severe host delays coincided with a Docker image pull and Trivy timeout. The connection timeout and missing CSR are the immediate errors. Neither establishes a specific resource leak or a cause for the historical Surefire exit. Capture a thread dump, process CPU, memory pressure, database readiness and worker lifecycle on recurrence. Rerun on an isolated CI host. Do not sum specialist tests or retries into suite counts.

## First full run

full91a.log recorded 158 tests with 157 passes, one failure, zero errors and zero skips. The rollover child returned 1 at the immediate readiness check after token initialization (resume91a.log). Operations.refresh returns early when a concurrent probe holds admission. The revised test polls for up to 30 seconds and still requires readiness plus a RESOLVED alert. This accommodates asynchronous recovery without changing production behavior. The precise cause of the original false result was not captured.

## Second full run

full91b.log recorded 158 passes, zero failures, errors or skips and BUILD SUCCESS. No Surefire forced shutdown was reported in this run. The new signature check, token recovery and backup freshness checks ran within the total. Repeated clean backend runs remain unestablished.

## Render attempts

Three browser checks timed out waiting for canvas ten. The enlarged viewport captured nine charts and a No data failure panel. Prometheus absent_over_time(pki_failures_total[30m]) returned 1. Signals registers counters on the first event. The fourth run verified all ten titles, explicit No data in the failure panel and nine visible canvases. The test requires ten charts when the series is present. No chart query, metric or alert was changed. Rendering with a populated failure series remains unverified.
