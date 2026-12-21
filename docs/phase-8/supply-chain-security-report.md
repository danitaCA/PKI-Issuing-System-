# Dependency and artifact review

Local verification on Windows, December 20–21. No source or secret values are sent to the OSV query scripts. They send publicly available package identifiers and versions. Keep scanner output, exported images, SBOMs and test logs in ignored build paths. Review locally. The CI workflow does not upload artifacts.

## Frontend

npm 11.8.0 and Node 24.11.1. The initial advisory report had three critical, two high and eleven moderate matches. Vitest, Tinypool and Vite affect development servers or test execution. The follow-redirects finding concerns the Node transport and ws concerns WebSocket processing. Neither proves exposure through Vue static files. Updated the compatible Vue plugin, Vite, Vitest, vue-tsc and lockfile, then reinstalled with lifecycle scripts disabled. The repeat TLS-verified audit returned zero critical or high and five moderate matches in @vue/test-utils, js-beautify, editorconfig, glob and minimatch. They are development dependencies. Keep untrusted glob patterns and workspaces out of tooling. Do not force a major downgrade to hide the report. Node 24.11.1 warned on two transitive engines. Use 24.15+ in CI.

    cd frontend
    npm ci --ignore-scripts
    npm audit --audit-level=high
    npm sbom --sbom-format cyclonedx

## Backend

Generate the SBOM with Maven from backend, then run the PowerShell script at the repository root.

    mvn -B org.cyclonedx:cyclonedx-maven-plugin:2.9.1:makeAggregateBom
    ./deploy/maven-advisories.ps1

The original CycloneDX 2.9.1 plugin output had 97 components. OSV querybatch returned 106 distinct GHSA records across 21 artifacts. Moving from Boot 3.3.4, BC 1.78.1 and springdoc 2.6.0 to 3.5.16, 1.87 and 2.8.17 reduced the candidate to 23 records. Severity metadata came from OSV's individual vulnerability records. Tomcat was exposed to proxy HTTP traffic and Jackson to API bodies. Treat these dependency surfaces as relevant even when an individual feature such as container DIGEST or FORM authentication is unused. No exploit attempts were made. The application uses the Spring security filter chain and JSON DTOs.

Final candidate overrides Tomcat 10.1.63, Jackson BOM 2.21.7, Commons Lang 3.18.0 and Log4j 2.25.5. The repeated OSV query left these three matches on Spring Framework 6.2.19. Keep all visible and re-evaluate on any new view technology or framework update. A Spring 7 migration changes the supported framework generation and requires a separate compatibility run.

|OSV match|Severity|Applicability assessment|
|---|---|---|
|[GHSA-549f-4rpc-3rw9](https://osv.dev/vulnerability/GHSA-549f-4rpc-3rw9)|Moderate|No server-rendered escaped HTML field-error view identified. Clients use JSON and Vue.|
|[GHSA-j9f9-w8pj-32f8](https://osv.dev/vulnerability/GHSA-j9f9-w8pj-32f8)|Critical|No server-sent event view fragments identified. Operational metrics are polled.|
|[GHSA-pc63-qcmh-9cmg](https://osv.dev/vulnerability/GHSA-pc63-qcmh-9cmg)|Critical|No XsltView or inferred wildcard view rendered by the API. The frontend is separately compiled.|

These are version matches with absent prerequisites in the reviewed configuration. No exception or suppression was added to scanning. The interrupted intermediate suite was replaced by a full run after the overrides. Application packages must still pass functional and interoperability checks.

For licensing, the original Maven inventory included Apache-2.0, EPL, MIT, BSD, CC0, two Hibernate LGPL entries and four entries without normalized license IDs (Connector/J and BC artifacts). The patched inventory still contains 97 components including six dual-labelled EPL/LGPL entries, one LGPL-only entry and four unnormalized entries. Preserve notices, confirm connector distribution terms and review updated transitive and container licenses before redistribution. No legal clearance is claimed.

## Tool coverage

Trivy 0.69.3 could not finish the 149.52 MiB vulnerability DB download (unexpected EOF). The direct working directory traversal timed out. The offline scan on the versionable source inventory completed with zero secret reports. The local path and credential checks provide additional narrow coverage. The original edge image had zero Trivy secret matches. The first application image scan timed out on the Windows mount. Copying the final saved image into the offline scanner container before scanning completed with zero reported secrets. The alternative OSV check read installed Alpine v3.24 source versions directly from Docker save layers. The first app had 41 advisory associations across 7 of 52 packages and the edge 68 across 8 of 60. The repeated patched-image check flagged BusyBox, Expat, GnuTLS, libfontenc, OpenSSL, SQLite and zlib in the lab app. Edge matches involved Brotli, BusyBox, curl, Expat, libxml2, libxslt, OpenSSL and zlib. The edge and token dependencies require particular review because both handle certificates. The lab image contains development tools absent from the production runtime. Treat these as release blockers pending patched digest qualification, reachability and severity review. OSV metadata does not cover arbitrary embedded binaries. No findings are suppressed.

    ./deploy/check-source.ps1
    ./deploy/scan-source.ps1
    ./deploy/scan-images.ps1
    python deploy/image-advisories.py

Use the verified lab project name and Docker Desktop amd64 images from the runbook. The image script exports only app and proxy without mounting the Docker socket. Never publish these files. The CI workflow also uses Trivy SBOM and image vulnerability scans and Semgrep for Java and TypeScript. CI and Semgrep have not run here. Complete SAST, image CVE and redistribution review remain mandatory. Automated matches are leads for triage, not evidence of exploitability or of safety.
