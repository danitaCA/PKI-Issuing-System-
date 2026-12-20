package com.pki.ca.service;

import java.time.*;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(propagation=Propagation.REQUIRES_NEW)
public class SigningJournal {
    private final JdbcTemplate db;
    private final Clock clock;

    public SigningJournal(JdbcTemplate db,Clock clock) {
        this.db=db;
        this.clock=clock;
    }

    public record Entry(long issuer,String serial,String pem) {}

    public Optional<Entry> lookup(long request) {
        return db.query("select ca_id,serial_number,signed_pem from signing_journal where request_id=?",
            (rs,row)->new Entry(rs.getLong(1),rs.getString(2),rs.getString(3)),request).stream().findFirst();
    }

    public void reserve(long request,long ca,String serial,long actor) {
        db.update("""
            insert into signing_journal(request_id,ca_id,serial_number,actor_id,started_at)
            values(?,?,?,?,?)
            """,request,ca,serial,actor,LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC));
    }

    public void record(long request,String serial,String pem) {
        if (pem==null || pem.isBlank() || db.update("""
            update signing_journal set signed_pem=?,signed_at=?
            where request_id=? and serial_number=? and signed_pem is null
            """,pem,LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC),request,serial)!=1)
            throw new IllegalStateException("Signing journal conflict");
    }
}
