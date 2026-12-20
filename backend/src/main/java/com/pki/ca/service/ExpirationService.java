package com.pki.ca.service;

import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExpirationService {
    private final JdbcTemplate db;
    private final Clock clock;

    public ExpirationService(JdbcTemplate db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.lifecycle.expiration-cron:0 * * * * *}", zone = "UTC")
    @Transactional
    public void expire() {
        var now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        var serials = db.queryForList("""
            select serial_number from certificates where status in ('ACTIVE','SUSPENDED')
            and not_after < ? order by not_after,id limit 500 for update
            """, String.class, now);
        for (String serial : serials) {
            if (db.update("""
                update certificates set status='EXPIRED',version=version+1
                where serial_number=? and status in ('ACTIVE','SUSPENDED') and not_after < ?
                """, serial, now) == 1) {
                audit(db,"CERTIFICATE_EXPIRED","scheduler","certificate",serial,now);
            }
        }
    }

    public static void audit(JdbcTemplate db, String event, String actor, String type, String id, LocalDateTime time) {
        db.update("""
            insert into audit_events(event_type,principal_username,resource_type,resource_id,outcome,created_at)
            values(?,?,?,?,'SUCCESS',?)
            """, event, actor, type, id, time);
    }
}
