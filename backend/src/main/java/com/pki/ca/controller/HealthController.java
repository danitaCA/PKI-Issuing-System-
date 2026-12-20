package com.pki.ca.controller;

import java.util.*;
import com.pki.ca.ops.*;
import com.pki.ca.security.UserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class HealthController {
    private final Operations operations;
    private final AlertStore alerts;
    private final JdbcTemplate db;
    private final Signals signals;
    private final AuditGuard audit;

    public HealthController(Operations operations,AlertStore alerts,JdbcTemplate db,Signals signals,AuditGuard audit) {
        this.operations=operations; this.alerts=alerts; this.db=db; this.signals=signals; this.audit=audit;
    }

    @GetMapping("/api/v1/system/health")
    public Map<String,String> live() { return Map.of("status","UP"); }

    @GetMapping("/api/v1/operations")
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER','AUDITOR')")
    public Map<String,Object> report() {
        return Map.of("sample",operations.snapshot(),"alerts",alerts.list(),
            "jobs",db.queryForList("select name,last_run,last_success,failures from ops_job"),
            "backups",db.queryForList("select started_at,verified_at,retain_until,result from ops_backup order by started_at desc limit 25"),
            "exercises",db.queryForList("select completed_at,outcome from ops_exercise order by completed_at desc limit 10"));
    }

    @PostMapping("/api/v1/operations/alerts/{id}/acknowledge")
    public void acknowledge(@PathVariable long id,@AuthenticationPrincipal UserPrincipal actor) {
        alerts.acknowledge(id,actor);
    }

    @PostMapping("/api/v1/operations/verify")
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER','AUDITOR')")
    public Map<String,Object> verify() {
        var proof=audit.verify();
        return proof==null?Map.of("status","UNKNOWN"):Map.of("status","VERIFIED","checkpoint",proof);
    }

    @GetMapping(value="/api/v1/operations/metrics",produces="text/plain;version=0.0.4;charset=utf-8")
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER','AUDITOR','METRICS')")
    public String metrics() { return signals.exposition(); }
}
