package com.pki.ca.service;

import com.pki.ca.entity.CaAuthority;
import com.pki.ca.enums.CaStatus;
import com.pki.ca.exception.*;
import com.pki.ca.crypto.Pkcs11HsmAdapter;
import java.time.*;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;

class AuthorityEligibilityTest {
    private final CaAuthority issuer=new CaAuthority();
    private final CaAuthorityService authorities=new CaAuthorityService(null,null,null);
    private final DriverManagerDataSource source=new DriverManagerDataSource(
        "jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1","sa","");
    private final JdbcTemplate db=new JdbcTemplate(source);

    @BeforeEach void setup() {
        db.execute("create table ca_control(id int,restricted int,request_cutoff bigint)");
        db.execute("insert into ca_control values(1,0,15)");
        db.execute("create table ca_authorities(id bigint primary key,status varchar(32))");
        db.execute("insert into ca_authorities values(1,'ACTIVE')");
        issuer.setId(1L);
        issuer.setStatus(CaStatus.ACTIVE);
        issuer.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        ReflectionTestUtils.setField(authorities,"db",db);
    }

    @Test void staleActiveEntityCannotSignAfterAnyDisablingTransition() {
        for(var target:CaStatus.values()) {
            if(target==CaStatus.ACTIVE) continue;
            db.update("update ca_authorities set status=?",target.name());
            assertThrows(ConflictException.class,()->authorities.lockForIssuance(issuer,16),target.name());
        }
    }

    @Test void containmentBarrierSurvivesReplacementAndRecovery() {
        assertThrows(ConflictException.class,()->authorities.lockForIssuance(issuer,15));
        authorities.lockForIssuance(issuer,16);
        db.update("update ca_control set restricted=1");
        assertThrows(ConflictException.class,()->authorities.lockForIssuance(issuer,16));
        assertThrows(IllegalStateException.class,()->new RecoveryGate(db));
    }

    @Test void expiredCryptoperiodBlocksOtherwiseValidIssuer() {
        issuer.setCreatedAt(issuer.getCreatedAt().minusYears(6));
        assertThrows(ConflictException.class,()->authorities.lockForIssuance(issuer,16));
    }

    @Test void issuanceWaitsForRetirementAndRechecksLockedState() throws Exception {
        try(var tx=source.getConnection();var pool=Executors.newSingleThreadExecutor()) {
            tx.setAutoCommit(false);
            try(var st=tx.createStatement()) {
                st.executeUpdate("update ca_authorities set status='RETIRING' where id=1");
            }
            var started=new CountDownLatch(1);
            var waiter=pool.submit(()->{
                started.countDown();
                assertThrows(ConflictException.class,()->authorities.lockForIssuance(issuer,16));
            });
            try {
                assertTrue(started.await(5,TimeUnit.SECONDS));
                assertThrows(TimeoutException.class,()->waiter.get(100,TimeUnit.MILLISECONDS));
            } finally { tx.commit(); }
            waiter.get(5,TimeUnit.SECONDS);
        }
    }

    @Test void missingHandleAndOccupiedAliasFailBeforeSigningOrGeneration() {
        var missing=new Pkcs11HsmAdapter();
        assertFalse(missing.keyExists("missing"));
        assertThrows(HsmOperationException.class,()->missing.getPrivateKey("missing"));
        var occupied=new Pkcs11HsmAdapter() {
            @Override public boolean isHsmAvailable() { return true; }
            @Override public boolean keyExists(String alias) { return true; }
        };
        assertThrows(HsmOperationException.class,()->occupied.generateKeyPairOnToken("existing","RSA",3072));
    }
}
