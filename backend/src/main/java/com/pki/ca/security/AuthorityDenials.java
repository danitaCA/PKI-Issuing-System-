package com.pki.ca.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AuthorityDenials {
    private final JdbcTemplate db;
    public AuthorityDenials(JdbcTemplate db) { this.db=db; }

    public void record(HttpServletRequest request) {
        String path=request.getRequestURI();
        if(!path.startsWith("/api/v1/issuers") && !path.startsWith("/api/v1/ca/")) return;
        var auth=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        try {
            db.update("""
                insert into audit_events(event_type,principal_username,resource_type,resource_id,outcome,created_at)
                values('AUTHORITY_DENIED',?,'authority',?,'FAILURE',?)
                """,auth==null?"anonymous":auth.getName(),request.getMethod(),java.time.LocalDateTime.now(java.time.ZoneOffset.UTC));
        } catch(RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(getClass()).error("Authority denial audit unavailable");
        }
    }
}