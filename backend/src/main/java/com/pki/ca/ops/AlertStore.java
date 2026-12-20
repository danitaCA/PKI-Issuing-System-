package com.pki.ca.ops;

import java.time.*;
import java.util.*;
import com.pki.ca.security.UserPrincipal;
import com.pki.ca.service.ExpirationService;
import com.pki.ca.exception.ConflictException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;

@Service
public class AlertStore {
    private final JdbcTemplate db;
    private final Clock clock;
    public AlertStore(JdbcTemplate db,Clock clock) { this.db=db; this.clock=clock; }
    LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC); }

    @Transactional
    public void observe(String source,boolean failing,boolean critical,long delay) {
        var time=now();
        if(failing) {
            if(db.update("update ops_alert set observed_at=? where active_source=?",time,source)==0 &&
                db.queryForObject("select count(*) from ops_alert where active_source=?",Integer.class,source)==0) {
                db.update("insert into ops_alert(source,severity,state,opened_at,observed_at) values(?,?,'OPEN',?,?)",
                    source,critical?"CRITICAL":"WARNING",time,time);
                ExpirationService.audit(db,"ALERT_OPENED","monitor","alert",source,time);
            }
        } else if(db.update("update ops_alert set state='RESOLVED',resolved_at=? where active_source=? and observed_at<=?",
                time,source,time.minusSeconds(delay))>0) {
            ExpirationService.audit(db,"ALERT_RESOLVED","monitor","alert",source,time);
        }
    }

    @Transactional
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER') and !hasRole('AUDITOR')")
    public void acknowledge(long id,UserPrincipal actor) {
        if(db.update("update ops_alert set state='ACKNOWLEDGED',acknowledged_at=?,acknowledged_by=? where id=? and state='OPEN'",
                now(),actor.getId(),id)!=1) throw new ConflictException("Alert no longer open","PKI-40970");
        ExpirationService.audit(db,"ALERT_ACKNOWLEDGED",actor.getUsername(),"alert",Long.toString(id),now());
    }

    public void job(String name,boolean success) {
        if(success) db.update("update ops_job set last_run=?,last_success=?,failures=0 where name=?",now(),now(),name);
        else db.update("update ops_job set last_run=?,failures=failures+1 where name=?",now(),name);
    }
    public List<Map<String,Object>> list() {
        return db.queryForList("select id,source,severity,state,opened_at,observed_at,acknowledged_at,resolved_at from ops_alert order by case when state='RESOLVED' then 1 else 0 end,id desc limit 100");
    }
}
