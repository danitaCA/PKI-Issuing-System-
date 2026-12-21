# Phase 8 implementation plan

Start from clean main at 9825cce over 86891bd. Preserve V1–V9, issuer lock order, REQUIRES_NEW signing evidence, independent audit authentication, offline root separation and the single Spring application. Stop before Phase 9.

1. Recheck the Phase 1 SRS §7 and quantitative NFR table against the Phase 3–7 implementation, remediation, rollover, recovery and monitoring reports. Run verify-mysql.ps1 and the Vue suite before changing application code. Keep the baseline separate from the final package.
2. Test Desktop Linux, image availability and actual scrape paths. Reserve host headroom for existing services. Use isolated schemas and test keys only.
3. Use an explicit JUnit driver outside default test discovery. Java HTTP and BC can check each signed OCSP answer and reuse the fixture without exporting credentials to a load generator. k6 and JMeter would need separate DER verification and provisioning. Compare bounded batches and MySQL EXPLAIN ANALYZE on the same data shape.
4. Inspect certificate list lazy loads, pagination, Hikari starvation during nested reservations, serialized issuer updates, full-prefix seal verification, CRL reads and native signer pressure. Bound admission before transactions. Never retry uncertain signing. Require evidence before adding schema changes since the vault binds the Flyway version.
5. Separate TLS edge, isolated monitoring and database, remove evaluation credentials from production UI, validate configuration and use external HSM custody. Evaluate identity-provider MFA separately.
6. Run dependency, license, secret and static checks, add CI, repeat regressions and report outstanding runtime and capacity gates. Keep raw artifacts under ignored paths.
