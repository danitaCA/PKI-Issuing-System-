package com.pki.ca.service;

import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@DependsOnDatabaseInitialization
public class RecoveryGate {
    public RecoveryGate(JdbcTemplate db) {
        if(db.queryForObject("select restricted from ca_control where id=1",Integer.class)!=0)
            throw new IllegalStateException("Offline recovery verification required");
    }
}