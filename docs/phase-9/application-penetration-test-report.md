# Application assessment scope and authorization matrix

No independent penetration test was performed. Existing functional denial and recovery assertions are first-party regression evidence. No adversarial assurance is inferred. Commission an independent assessment with written rules of engagement before pilot.

## Application policy inventory

Base /api/v1. Grouped routes have identical coarse eligibility. A = CA_ADMIN, R = RA_OPERATOR, S = SECURITY_OFFICER, U = AUDITOR, E = END_ENTITY. All means those five authenticated roles. Public includes anonymous callers. Omitted roles have no grant. An asterisk excludes identities also holding AUDITOR. Actual authorization also depends on account, ownership, state, independent operator and profile checks. This table describes declared gates, not successful execution of every role and object pair.

|Method and paths|Eligible|Additional boundary|
|---|---|---|
|POST auth/login, auth/refresh, auth/register|Public|Credentials, refresh or registration policy|
|GET auth/me and POST auth/logout|All|Current identity|
|GET system/health|Public|Summary|
|GET admin/users and admin/users/{id}, POST admin/users, PUT admin/users/{id}, POST admin/users/{id}/lock and /unlock|A*|User administration|
|GET ca|All|Authority status|
|GET ca/issuer.der, ca/certificate, ca/chain|Public|Public artifacts|
|POST ca/init, ca/import-cert|A|Check lifecycle delegation and state|
|POST ca/requests/{id}/issue|A R|Revalidated approval, key and journal|
|GET profiles and profiles/{code}|All|Read only|
|POST enrollment/requests and enrollment/requests/{id}/cancel|E R A|Identity and workflow checks|
|GET enrollment/requests and enrollment/requests/{id}|All|Scoped record visibility|
|POST ra/requests/{id}/approve|R A S|Approval policy and distinct actors|
|POST ra/requests/{id}/reject|R A|Request state|
|GET certificates|A R S U|Inventory|
|GET certificates/my|E|Own certificates|
|GET certificates/{serial}|All|End-entity scope|
|GET certificates/{serial}/download|Public|Public certificate|
|POST certificates/{serial}/renew|E*|Prior certificate binding|
|POST certificates/{serial}/revoke|A S*|Auditor exclusion applies to both roles|
|GET certificates/{serial}/audit|A S U|Audit read|
|GET issuers and issuers/{id}/affected|A S U|Inventory|
|GET issuers/{id}/csr and POST issuers/{id}/abandon|A*|Pending issuer|
|POST issuers/{id}/activate, /compromise, /retire|S*|AuthorityLifecycle checks|
|GET issuers/{id}/issuer.der, /chain, /crl/current|Public|Issuer-specific publication|
|GET crl/current and POST ocsp|Public|Published DER and binary requests|
|GET crl/status, crl/history, ocsp/status|A S U|Status administration|
|POST crl/generate|A S*|Both exclude auditor|
|GET operations and POST operations/verify|A S U|Operational status|
|GET operations/metrics|A S U and METRICS|Separate scraper identity|
|POST operations/alerts/{id}/acknowledge|A S*|AlertStore excludes auditor for both|

Inventory derived from controller annotations, SecurityConfig, AuthorityLifecycle and AlertStore at the checkpoint. Outside the prefix, liveness and readiness are public in the filter chain, other actuator paths denied. Documentation paths are permitted where enabled. OPTIONS is allowed for preflight. Edge publication rules further restrict access.

## Session assurance

SecurityConfig specifies BCrypt cost 12, stateless sessions and disabled CSRF. The browser client uses sessionStorage for bearer material. Script access makes XSS prevention important. Reassess CSRF before introducing automatic cookie credentials. AuthenticationIntegrationTest, RefreshTokenSecurityTest, RbacAuthorizationIntegrationTest and EnrollmentWorkflowIntegrationTest cover selected flows. They do not certify all algorithm, issuer, audience, enumeration, immediate privilege withdrawal, refresh concurrency, cross-origin and session fixation cases. Require role-by-object evidence, multi-role decisions and external identity-provider verification. Apply the [MFA contract](../phase-8/mfa-security-verification.md) including binding, recovery and failure behavior. It remains unimplemented.

## Phase 9.1 inventory change

Anonymous POST /api/v1/validation/verify-cert accepts JSON PEM or DER. See [verification scope](adversarial-verification-report.md). Independent testing remains outstanding.
