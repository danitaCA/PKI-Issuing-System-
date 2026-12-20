package com.pki.ca.controller;

import com.pki.ca.MySqlSupport;
import com.pki.ca.service.*;
import com.pki.ca.dto.request.EnrollmentSubmissionRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MySqlWorkflowTest extends EnrollmentWorkflowIntegrationTest {
    @DynamicPropertySource
    static void mysql(DynamicPropertyRegistry registry) {
        MySqlSupport.configure(registry,"pki_workflow");
    }

    @Autowired JdbcTemplate db;
    @Autowired StatusService publisher;
    @Autowired SigningJournal journal;
    @Autowired ObjectMapper json;
    @Autowired TransactionTemplate tx;

    @Test void mysqlIsolationAndRollback() throws Exception {
        assertEquals("READ-COMMITTED",db.queryForObject("select @@transaction_isolation",String.class));
        db.execute("create table audit_lock_probe(id int primary key,n int) engine=InnoDB");
        db.update("insert into audit_lock_probe values(1,0),(2,0)");
        try (var pool=Executors.newFixedThreadPool(2)) {
            var gate=new CyclicBarrier(2);
            List<Future<Boolean>> results=new ArrayList<>();
            for (int id:List.of(1,2)) results.add(pool.submit(()-> {
                try {
                    tx.executeWithoutResult(t -> {
                        db.update("update audit_lock_probe set n=n+1 where id=?",id);
                        try { gate.await(20,TimeUnit.SECONDS); }
                        catch (Exception e) { throw new IllegalStateException(e); }
                        db.update("update audit_lock_probe set n=n+1 where id=?",3-id);
                    });
                    return true;
                } catch (org.springframework.dao.PessimisticLockingFailureException victim) { return false; }
            }));
            assertNotEquals(results.get(0).get(),results.get(1).get());
            assertEquals(2,db.queryForObject("select sum(n) from audit_lock_probe",Integer.class));
            assertThrows(org.springframework.dao.DuplicateKeyException.class,()->db.update("insert into audit_lock_probe values(1,2)"));
        } finally { db.execute("drop table audit_lock_probe"); }
    }

    @Test void uncertainSignatureSurvivesOuterRollback() {
        tx.executeWithoutResult(t -> {
            journal.reserve(999999L,1L,"00000000000000000000000000ffffff",1L);
            t.setRollbackOnly();
        });
        assertNull(journal.lookup(999999L).orElseThrow().pem());
        assertThrows(org.springframework.dao.DuplicateKeyException.class,
            ()->journal.reserve(999999L,1L,"00000000000000000000000000fffffe",1L));
    }

    @Test void concurrentPublication() throws Exception {
        long initial=publisher.generate("test");
        try (var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->publisher.generate("test"));
            var b=pool.submit(()->publisher.generate("test"));
            assertEquals(Set.of(initial+1,initial+2),Set.of(a.get(),b.get()));
        }
        var prior=publisher.current();
        tx.executeWithoutResult(t -> {
            try { publisher.generate("test"); }
            catch (Exception e) { throw new IllegalStateException(e); }
            t.setRollbackOnly();
        });
        assertArrayEquals(prior,publisher.current());
        tx.executeWithoutResult(t -> {
            db.update("update crl_sequences set last_crl_number=0");
            assertThrows(IllegalStateException.class,()->publisher.generate("test"));
            t.setRollbackOnly();
        });
    }

    private String body() throws Exception {
        return json.writeValueAsString(new EnrollmentSubmissionRequest("TLS_SERVER",30,
            createCsrPem(2048,"CN=renew.internal.corp","renew.internal.corp")));
    }

    @Test void onePendingRenewal() throws Exception {
        var response=mockMvc.perform(post("/api/v1/enrollment/requests").header("Authorization","Bearer "+tokenEndEntityA)
            .contentType("application/json").content(body())).andExpect(status().isCreated()).andReturn();
        long id=json.readTree(response.getResponse().getContentAsString()).get("requestId").asLong();
        String serial=approveAndIssue(id);
        try (var pool=Executors.newFixedThreadPool(2)) {
            var gate=new CyclicBarrier(2);
            var results=new ArrayList<Future<Integer>>();
            for (String payload:List.of(body(),body())) results.add(pool.submit(()->{
                gate.await(15,TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/v1/certificates/"+serial+"/renew")
                    .header("Authorization","Bearer "+tokenEndEntityA).contentType("application/json").content(payload))
                    .andReturn().getResponse().getStatus();
            }));
            assertEquals(Set.of(200,409),Set.of(results.get(0).get(),results.get(1).get()));
            assertEquals(1,db.queryForObject("select count(*) from enrollment_requests where renewed_certificate_serial=?",Integer.class,serial));
        } finally {
            db.update("delete from certificates where serial_number=?",serial);
            db.update("delete from issuance_attempts where request_id=?",id);
        }
    }
}
