package com.pki.ca.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pki.ca.dto.request.*;
import com.pki.ca.ops.AuditCustody;
import com.pki.ca.service.StatusService;
import com.zaxxer.hikari.HikariDataSource;
import java.io.*;
import java.lang.management.ManagementFactory;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.cert.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.bouncycastle.cert.ocsp.*;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.operator.jcajce.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.junit.jupiter.api.Assertions.*;

/** Explicit -Dtest=LocalWorkload only. No configurable remote target. */
class LocalWorkload {
    final LiveInteropTest server=new LiveInteropTest();
    final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    final ObjectMapper json=new ObjectMapper();
    final EnrollmentWorkflowIntegrationTest users=new EnrollmentWorkflowIntegrationTest();
    final com.sun.management.OperatingSystemMXBean os=(com.sun.management.OperatingSystemMXBean)ManagementFactory.getOperatingSystemMXBean();
    HikariDataSource pool;
    interface Action { void run(int i) throws Exception; }

    void batch(String label,int workers,int n,Action action) throws Exception {
        for(int wait=0;wait<30 && os.getFreeMemorySize()<512L*1024*1024;wait++) Thread.sleep(1000);
        if(os.getFreeMemorySize()<512L*1024*1024) throw new IllegalStateException("Host memory floor");
        var times=new ConcurrentLinkedQueue<Double>();
        var peak=new AtomicInteger();
        var pending=new AtomicInteger();
        var first=new AtomicReference<Exception>();
        long cpu=os.getProcessCpuTime(), start=System.nanoTime();
        try(var exec=Executors.newFixedThreadPool(workers)) {
            var jobs=new ArrayList<Future<?>>();
            for(int w=0;w<workers;w++) {
                int offset=w;
                jobs.add(exec.submit(()->{
                    for(int i=offset;i<n;i+=workers) {
                        long from=System.nanoTime();
                        try {
                            action.run(i);
                            times.add((System.nanoTime()-from)/1e6);
                        } catch(Exception ex) { first.compareAndSet(null,ex); }
                        peak.accumulateAndGet(pool.getHikariPoolMXBean().getActiveConnections(),Math::max);
                        pending.accumulateAndGet(pool.getHikariPoolMXBean().getThreadsAwaitingConnection(),Math::max);
                    }
                }));
            }
            for(var job:jobs) job.get(120,TimeUnit.SECONDS);
        }
        double wall=(System.nanoTime()-start)/1e9;
        var sorted=times.stream().sorted().toList();
        int count=sorted.size();
        System.out.printf(Locale.ROOT,"BENCH %s %s %d %d %d %.3f %.2f %.2f",Instant.now(),label,workers,n,n-count,wall,n/wall,count/wall);
        for(double q:new double[]{.5,.95,.99,1})
            System.out.printf(Locale.ROOT," %.2f",count==0?0:sorted.get((int)Math.ceil(q*count)-1));
        System.out.printf(Locale.ROOT," %.1f %d %d %d%n",(os.getProcessCpuTime()-cpu)/1e7/wall/os.getAvailableProcessors(),
            ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed()>>20,peak.get(),pending.get());
        if(first.get()!=null) throw first.get();
    }

    byte[] call(String route,String token,Object body) throws Exception {
        var req=HttpRequest.newBuilder(URI.create(server.base+route)).timeout(Duration.ofSeconds(15));
        if(token!=null) req.header("Authorization","Bearer "+token);
        if(body!=null) {
            var data=body instanceof byte[] bytes?bytes:json.writeValueAsBytes(body);
            req.header("Content-Type",body instanceof byte[]?"application/ocsp-request":"application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(data));
        }
        var response=client.send(req.build(),HttpResponse.BodyHandlers.ofByteArray());
        if(response.statusCode()/100!=2) throw new IOException("HTTP "+response.statusCode()+" "+route.split("/")[0]);
        return response.body();
    }

    @Test void loopback(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        assertEquals("0",System.getenv("SOFTHSM2_SLOT_INDEX"));
        assertNotNull(System.getenv("SOFTHSM2_CONF"));
        long start=System.nanoTime();
        try(var app=server.start(true)) {
            pool=app.getBean(HikariDataSource.class);
            var db=app.getBean(JdbcTemplate.class);
            System.out.println("ENV "+Runtime.version()+" heapMiB="+(Runtime.getRuntime().maxMemory()>>20)
                +" MySQL="+db.queryForObject("select version()",String.class)+" pool="+pool.getMaximumPoolSize()
                +" startupMs="+(System.nanoTime()-start)/1000000);
            var mvc=MockMvcBuilders.webAppContextSetup(app).apply(springSecurity()).build();
            app.getBeanFactory().registerSingleton("auditMockMvc",mvc);
            app.getAutowireCapableBeanFactory().autowireBean(users);
            users.setUp();
            String ee=users.tokenEndEntityA,ra=users.tokenRaOperator1,officer=users.tokenSecurityOfficer;
            int n=12;
            var forms=new EnrollmentSubmissionRequest[n+1];
            for(int i=0;i<=n;i++){
                String host="bench"+(i%n)+".internal.corp";
                forms[i]=new EnrollmentSubmissionRequest("TLS_SERVER",30,users.createCsrPem(2048,"CN="+host,host));
            }
            var ids=new long[n];
            var serial=new String[n];
            Action submit=i->ids[i]=json.readTree(call("enrollment/requests",ee,forms[i])).required("requestId").asLong();
            Action approve=i->call("ra/requests/"+ids[i]+"/approve",ra,new ApproveRequestDto("Identity checked"));
            Action issue=i->serial[i]=json.readTree(call("ca/requests/"+ids[i]+"/issue",ra,Map.of())).required("serialNumber").asText();
            batch("login",1,3,i->call("auth/login",null,Map.of("username","test_ee_user_a","password","TestPassword123!")));
            batch("warm",1,1,i->{submit.run(0);approve.run(0);issue.run(0);});
            batch("submit",3,n-1,i->submit.run(i+1));
            batch("approve",2,n-1,i->approve.run(i+1));
            batch("sequential",1,6,i->issue.run(i+1));
            batch("burst",3,5,i->issue.run(i+7));
            assertEquals(n,new HashSet<>(Arrays.asList(serial)).size());
            String path="certificates/"+serial[0];
            batch("metadata",2,20,i->call(path,ee,null));
            batch("download",2,20,i->call(path+"/download?format=pem",null,null));
            var factoryBean=app.getBean(jakarta.persistence.EntityManagerFactory.class);
            var stats=factoryBean.unwrap(org.hibernate.SessionFactory.class).getStatistics();
            stats.setStatisticsEnabled(true);
            for(boolean fetch:List.of(false,true)) {
                long before=stats.getPrepareStatementCount();
                try(var em=factoryBean.createEntityManager()) {
                    var query="select c from Certificate c "+(fetch?"join fetch c.enrollmentRequest e join fetch e.profile ":"")+"order by c.createdAt desc,c.id desc";
                    var page=em.createQuery(query,com.pki.ca.entity.Certificate.class).setMaxResults(10).getResultList();
                    assertEquals(10,page.size());
                    page.forEach(c->assertNotNull(c.getEnrollmentRequest().getProfile().getProfileCode()));
                }
                System.out.println("PAGE fetch="+fetch+" statements="+(stats.getPrepareStatementCount()-before));
            }
            stats.setStatisticsEnabled(false);
            batch("page",2,12,i->call("certificates/my?size=10",ee,null));
            batch("renew",1,1,i->call(path+"/renew",ee,forms[n]));
            var factory=CertificateFactory.getInstance("X.509");
            var issuer=(X509Certificate)factory.generateCertificate(new ByteArrayInputStream(server.get("ca/issuer.der")));
            var leaf=(X509Certificate)factory.generateCertificate(new ByteArrayInputStream(server.get(path+"/download?format=pem")));
            var id=new CertificateID(new JcaDigestCalculatorProviderBuilder().build().get(CertificateID.HASH_SHA1),
                new JcaX509CertificateHolder(issuer),leaf.getSerialNumber());
            var request=new OCSPReqBuilder().addRequest(id).build().getEncoded();
            Action status=i->{
                var result=(BasicOCSPResp)new OCSPResp(call("ocsp",null,request)).getResponseObject();
                assertTrue(result.isSignatureValid(new JcaContentVerifierProviderBuilder().build(issuer.getPublicKey())));
                var single=result.getResponses()[0];
                assertEquals(id,single.getCertID());
                if(i<0) assertInstanceOf(RevokedStatus.class,single.getCertStatus());
                else assertNull(single.getCertStatus());
            };
            status.run(0);
            for(int c:new int[]{1,2,4}) batch("ocsp",c,60,status);
            Action revoke=i->call("certificates/"+serial[i]+"/revoke",officer,
                Map.of("reason","KEY_COMPROMISE","justification","Controlled verification"));
            var service=app.getBean(StatusService.class);
            batch("mixed",4,8,i->{if(i%2==0) revoke.run(1+i/2);else status.run(i);});
            batch("crl4",1,2,i->service.generate("benchmark"));
            int seconds=Integer.parseInt(System.getenv().getOrDefault("PKI_BENCH_SECONDS","0"));
            assertTrue(seconds>=0 && seconds<=120);
            int extra=seconds==0?0:4;
            batch("revoke",2,7-extra,i->revoke.run(5+i));
            batch("propagation",1,1,i->{
                revoke.run(0);
                status.run(-1);
                long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
                while(System.nanoTime()<deadline) {
                    try {
                        var crl=(X509CRL)factory.generateCRL(new ByteArrayInputStream(call("crl/current",null,null)));
                        crl.verify(issuer.getPublicKey());
                        if(crl.isRevoked(leaf)) return;
                    } catch(IOException unavailable) { /* publication pending */ }
                    Thread.sleep(100);
                }
                fail("Publication timeout");
            });
            if(extra>0) {
                var pendingLeaves=new ArrayList<X509Certificate>();
                for(int i=n-extra;i<n;i++) {
                    var bytes=server.get("certificates/"+serial[i]+"/download?format=pem");
                    pendingLeaves.add((X509Certificate)factory.generateCertificate(new ByteArrayInputStream(bytes)));
                }
                batch("publication",1,extra,i->{
                    revoke.run(n-extra+i);
                    long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
                    while(System.nanoTime()<deadline) {
                        try {
                            var crl=(X509CRL)factory.generateCRL(new ByteArrayInputStream(call("crl/current",null,null)));
                            crl.verify(issuer.getPublicKey());
                            if(crl.isRevoked(pendingLeaves.get(i))) return;
                        } catch(IOException unavailable) { /* wait for scheduled publication */ }
                        Thread.sleep(100);
                    }
                    fail("Scheduled CRL timeout");
                });
            }
            batch("crl12",2,4,i->service.generate("benchmark"));
            batch("revoked",4,120,i->status.run(-1));
            long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(seconds);
            while(System.nanoTime()<until) batch("sustained",2,100,i->status.run(-1));
            var held=new ArrayList<java.sql.Connection>();
            long exhausted=System.nanoTime();
            try {
                // A scheduler may already own a connection. Expect exhaustion during
                // the acquisition sequence, not exclusively on the last attempt.
                assertThrows(java.sql.SQLTransientConnectionException.class,()->{
                    for(int i=0;i<=pool.getMaximumPoolSize();i++) held.add(pool.getConnection());
                });
                assertFalse(held.isEmpty());
                assertEquals(pool.getMaximumPoolSize(),pool.getHikariPoolMXBean().getTotalConnections());
                assertTrue(System.nanoTime()-exhausted>=TimeUnit.MILLISECONDS.toNanos(pool.getConnectionTimeout()-100));
            } finally {
                for(var conn:held) conn.close();
            }
            status.run(-1);
            System.out.println("POOL timeout and revoked recovery ms="+(System.nanoTime()-exhausted)/1000000);
            var key=new byte[32];
            new java.security.SecureRandom().nextBytes(key);
            var store=new AuditCustody(db,dir,"bench",key,1,Duration.ofHours(1));
            store.seal(0);
            batch("audit",1,10,i->store.verify());
            System.out.println("HSM "+app.getBean(com.pki.ca.ops.Signals.class).exposition().lines()
                .filter(s->s.contains("hsm_sign")).toList());
            ManagementFactory.getGarbageCollectorMXBeans().forEach(gc->System.out.println("GC8 "+gc.getName()+" "+gc.getCollectionCount()+" "+gc.getCollectionTime()));
            for(String sql:List.of("select * from certificates where serial_number='"+serial[0]+"'",
                "select * from certificates where ca_id=1 and status='ACTIVE' order by not_after limit 10",
                "select * from enrollment_requests where status='PENDING_REVIEW' order by id limit 10",
                "select * from revocation_records where certificate_id=1",
                "select serial_number from revocation_records where ca_id=1 order by id",
                "select c.status,r.revocation_date from certificates c left join revocation_records r on r.certificate_id=c.id where c.ca_id=1 and c.serial_number='"+serial[0]+"'",
                "select id from audit_events order by id limit 100","select * from signing_journal where request_id=1",
                "select * from ops_alert where state='OPEN' order by observed_at limit 10","select count(*) from ops_backup"))
                System.out.println("PLAN "+db.queryForObject("explain analyze "+sql,String.class).replace(serial[0],"SERIAL").replace('\n',' '));
        }
    }
}
