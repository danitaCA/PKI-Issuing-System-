package com.pki.ca.ops;

import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AuditGuard {
    private final Environment env;
    private final JdbcTemplate db;
    public AuditGuard(Environment env,JdbcTemplate db) { this.env=env; this.db=db; }

    public boolean required() {
        return env.getProperty("app.ops.audit-required",Boolean.class,false) || env.containsProperty("PKI_AUDIT_DIR")
            || db.queryForObject("select required_seq from ops_custody where id=1",Long.class)>0;
    }

    public AuditCustody.Evidence verify() {
        if(!required()) return null;
        try { return AuditCustody.from(db,env::getProperty).verify(); }
        catch(Exception invalid) { throw new IllegalStateException("Independent audit verification unavailable"); }
    }
}
