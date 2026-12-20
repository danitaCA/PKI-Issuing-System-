package com.pki.ca.ops;

import java.nio.file.*;
import java.util.*;
import java.time.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.junit.jupiter.api.Assertions.*;

class CheckpointTest {
    @org.junit.jupiter.api.io.TempDir Path storage;
    private final JdbcTemplate db=new JdbcTemplate(new DriverManagerDataSource(
        "jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1","sa",""));
    private AuditCustody seals;
    private final byte[] key=new byte[32];

    @BeforeEach void prepare() throws Exception {
        new java.security.SecureRandom().nextBytes(key);
        db.execute("create table ops_custody(id int,required_seq bigint,sealed_position bigint)");
        db.execute("insert into ops_custody values(1,0,0)");
        db.execute("create table audit_events(id bigint primary key, details varchar)");
        db.execute("insert into audit_events values(1,'one'),(3,null)");
        seals=new AuditCustody(db,storage,"test",key,1,Duration.ofHours(1));
        seals.seal(0);
    }

    @Test void missingOrModifiedCheckpointFailsClosed() throws Exception {
        Path file=storage.resolve("test-1.seal");
        Files.writeString(file,Files.readString(file).replace("test","other"));
        assertThrows(IllegalStateException.class,seals::verify);
        Files.delete(file);
        assertThrows(IllegalStateException.class,seals::verify);
        assertThrows(IllegalStateException.class,()->seals.seal(0));
    }

    @Test void databaseAndLatestSealRollbackRequiresIndependentFloor() throws Exception {
        db.execute("insert into audit_events values(5,'new')");
        assertEquals(1,seals.verify().pending());
        seals.seal(1);
        assertEquals(2,seals.verify().sequence());
        db.execute("delete from audit_events where id=5");
        assertThrows(IllegalStateException.class,seals::verify);
        Files.delete(storage.resolve("test-2.seal"));
        assertThrows(IllegalStateException.class,seals::verify);
        db.execute("update ops_custody set required_seq=1,sealed_position=3");
        var fixed=new AuditCustody(db,storage,"test",key,2,Duration.ofHours(1));
        assertThrows(IllegalStateException.class,fixed::verify);
    }

    @Test void tamperedHistoricalPayloadCannotBeResealed() {
        db.execute("update audit_events set details='rewritten' where id=1");
        assertThrows(IllegalStateException.class,seals::verify);
        assertThrows(IllegalStateException.class,()->seals.seal(1));
    }

    @Test void externalKeyAndSystemIdentityRequired() {
        var wrong=new AuditCustody(db,storage,"test",new byte[32],1,Duration.ofHours(1));
        assertThrows(IllegalStateException.class,wrong::verify);
        var other=new AuditCustody(db,storage,"other",key,1,Duration.ofHours(1));
        assertThrows(IllegalStateException.class,other::verify);
    }
}
