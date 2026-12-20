package com.pki.ca.service;

import java.time.*;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class CrlPublication {
    private final StatusService status;
    private final JdbcTemplate db;
    private final Clock clock;
    private final boolean enabled;
    private final int maxBackoff;
    private volatile int failures;
    private volatile String tickOutcome="skipped";
    public String tickOutcome() { return tickOutcome; }
    private volatile Instant retry = Instant.EPOCH;
    private volatile String result = "NOT_CHECKED";

    public CrlPublication(StatusService status, JdbcTemplate db, Clock clock,
            @Value("${app.crl.enabled:true}") boolean enabled,
            @Value("${app.crl.max-backoff-seconds:60}") int maxBackoff) {
        this.status=status;
        this.db=db;
        this.clock=clock;
        this.enabled=enabled;
        if (maxBackoff<1 || maxBackoff>3600) throw new IllegalArgumentException("Invalid CRL retry cap");
        this.maxBackoff=maxBackoff;
    }

    @Scheduled(fixedDelayString="${app.crl.poll-ms:15000}",initialDelayString="${app.crl.poll-ms:15000}")
    public void tick() {
        tickOutcome="skipped";
        if (!enabled || clock.instant().isBefore(retry)) return;
        tickOutcome="ok";
        try {
            for(Long id:db.queryForList("select id from ca_authorities where status='RETIRING'",Long.class)) {
                try { status.refreshIssuer(id); }
                catch(Exception e) { tickOutcome="failed"; record("CRL_FAILED","scheduler","FAILURE"); }
            }
            run(null);
        }
        catch (Exception failure) {
            tickOutcome="failed";
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("CRL publication unavailable. Retry after {}",retry);
        }
    }

    public synchronized long run(String actor) throws Exception {
        String principal = actor==null ? "scheduler" : actor;
        try {
            if (failures>0) record("CRL_RETRY",principal,"ATTEMPT");
            long number = actor==null ? status.publishIfDue() : status.generate(actor);
            failures=0;
            retry=Instant.EPOCH;
            result=number==0 ? "UNCHANGED" : "PUBLISHED";
            return number;
        } catch (Exception e) {
            failures=Math.min(30,failures+1);
            retry=clock.instant().plusSeconds(Math.min(maxBackoff,1L<<failures));
            result="FAILED";
            record("CRL_FAILED",principal,"FAILURE");
            throw e;
        }
    }

    private void record(String event,String actor,String outcome) {
        try {
            db.update("""
                insert into audit_events(event_type,principal_username,resource_type,resource_id,outcome,created_at)
                values(?,?,'crl','active',?,?)
                """,event,actor,outcome,LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC));
        } catch (RuntimeException unavailable) {
            org.slf4j.LoggerFactory.getLogger(getClass()).error("CRL audit unavailable for {}",event);
        }
    }

    public Map<String,Object> health() {
        boolean current;
        try { status.current(); current=true; }
        catch (RuntimeException e) { current=false; }
        return Map.of("automatic",enabled,"current",current,"lastCheck",result,
                "consecutiveFailures",failures,"retryAfter",retry);
    }
}
