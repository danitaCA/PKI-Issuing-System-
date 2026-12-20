package com.pki.ca.service;

import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.junit.jupiter.api.Assertions.*;

class ExpirationTest {
    @Test void inclusiveBoundaryAndTerminalStates() {
        var db = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:expiry;MODE=MySQL;DB_CLOSE_DELAY=-1"));
        db.execute("create table certificates(id int,serial_number varchar,status varchar,version int,not_after timestamp)");
        db.execute("create table audit_events(event_type varchar,principal_username varchar,resource_type varchar,resource_id varchar,outcome varchar,created_at timestamp)");
        db.execute("insert into certificates values(1,'01','ACTIVE',0,'2026-01-01'),(2,'02','REVOKED',0,'2025-01-01')");
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("Africa/Nairobi"));
        new ExpirationService(db,clock).expire();
        assertEquals(0,db.queryForObject("select count(*) from audit_events",Integer.class));
        var job = new ExpirationService(db,Clock.offset(clock,Duration.ofSeconds(1)));
        job.expire();
        job.expire();
        assertEquals("EXPIRED",db.queryForObject("select status from certificates where id=1",String.class));
        assertEquals(1,db.queryForObject("select count(*) from audit_events",Integer.class));
    }
}
