package com.pki.ca.ops;

import ch.qos.logback.classic.*;
import ch.qos.logback.classic.spi.LoggingEvent;
import com.pki.ca.crypto.CryptoProvider;
import com.pki.ca.service.*;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MonitoringTest {
    private final SimpleMeterRegistry meters=new SimpleMeterRegistry();
    private final DefaultListableBeanFactory factory=new DefaultListableBeanFactory();
    private final Signals signals;
    MonitoringTest() {
        factory.registerSingleton("meters",meters);
        signals=new Signals(factory.getBeanProvider(MeterRegistry.class));
    }

    @Test void sensitiveFieldsAndNewlinesNeverReachEncodedOutput() throws Exception {
        var event=new LoggingEvent();
        event.setTimeStamp(1);
        event.setLevel(Level.ERROR);
        event.setMessage("AUDIT [ACCESS_DENIED]: Bearer secret\r\nforged private key password pin=1234");
        event.setLoggerName("com.pki.ca.security.Validator");
        event.setMDCPropertyMap(Map.of("requestId","user\nname","operation","fake\r\nevent","outcome","\n"));
        String output=new String(new SafeEncoder().encode(event),java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(1,output.lines().count());
        assertEquals("ACCESS_DENIED",new com.fasterxml.jackson.databind.ObjectMapper().readTree(output).get("event").asText());
        assertFalse(output.matches("(?s).*(secret|password|1234|forged|private key|fake).*"));
    }

    @Test void boundedMetricFamiliesIgnoreArbitraryRegistryLabels() {
        for(int n=0;n<500;n++) {
            meters.counter("other.events","identity","secret-"+n).increment();
            signals.elapsed("issuance","ok",System.nanoTime());
        }
        var output=signals.exposition();
        assertFalse(output.contains("secret"));
        assertEquals(2,output.lines().count());
        assertTrue(output.contains(" 500\n"));
    }

    @Test void databaseOutageFailsReadinessWithoutHsmWork() {
        var db=mock(JdbcTemplate.class);
        when(db.queryForObject(anyString(),eq(Long.class),any(Object[].class)))
            .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("offline"));
        var token=mock(CryptoProvider.class);
        var ops=new Operations(db,token,null,null,signals,null,null,Clock.systemUTC());
        try {
            ops.refresh();
            assertEquals("UNAVAILABLE",ops.snapshot().get("database"));
            assertEquals("DOWN",ops.health().getStatus().getCode());
            verifyNoInteractions(token);
        } finally { ops.shutdown(); }
    }

    @Test void timeoutBeforeDispatchDoesNotDisableFutureSamples() throws Exception {
        var db=mock(JdbcTemplate.class);
        when(db.queryForObject(anyString(),eq(Long.class),any(Object[].class)))
            .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("offline"));
        var ops=new Operations(db,mock(CryptoProvider.class),null,null,signals,null,null,Clock.systemUTC());
        var worker=(java.util.concurrent.ExecutorService)
            org.springframework.test.util.ReflectionTestUtils.getField(ops,"worker");
        var latch=new java.util.concurrent.CountDownLatch(1);
        try {
            worker.submit(()->{ latch.await(); return null; });
            org.springframework.test.util.ReflectionTestUtils.setField(ops,"timeout",10L);
            ops.refresh();
            assertFalse((boolean)ops.snapshot().get("ready"));
            verifyNoInteractions(db);
            latch.countDown();
            worker.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            org.springframework.test.util.ReflectionTestUtils.setField(ops,"timeout",4000L);
            ops.refresh();
            verify(db).queryForObject(anyString(),eq(Long.class),any(Object[].class));
        } finally { latch.countDown(); ops.shutdown(); }
    }

    @Test void scheduledFailureAndRecoveryPreserveSuccessTime() {
        var db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:job;DB_CLOSE_DELAY=-1","sa",""));
        db.execute("create table ops_job(name varchar,last_run timestamp,last_success timestamp,failures int)");
        db.execute("insert into ops_job values('expiration',null,null,0)");
        var alerts=new AlertStore(db,Clock.systemUTC());
        alerts.job("expiration",false);
        assertEquals(1,db.queryForObject("select failures from ops_job",Integer.class));
        assertNull(db.queryForObject("select last_success from ops_job",LocalDateTime.class));
        alerts.job("expiration",true);
        assertEquals(0,db.queryForObject("select failures from ops_job",Integer.class));
        assertNotNull(db.queryForObject("select last_success from ops_job",LocalDateTime.class));
    }

    @Test void recheckingOldArchiveDoesNotResetRecoveryPoint() {
        var db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:backup;DB_CLOSE_DELAY=-1","sa",""));
        db.execute("create table ops_backup(started_at timestamp,verified_at timestamp,result varchar)");
        var now=LocalDateTime.of(2026,12,20,12,0);
        db.update("insert into ops_backup values(?,?,'VERIFIED')",now.minusDays(3),now);
        assertEquals(259200,Operations.backupAge(db,now));
        db.update("update ops_backup set result='INVALID'");
        assertEquals(-1,Operations.backupAge(db,now));
    }

    @Test void productionRefusesMissingCustodyAndDatabaseSettings() {
        assertThrows(IllegalStateException.class,()->new ProductionPolicy(new MockEnvironment(),mock(AuditGuard.class)));
    }
}
