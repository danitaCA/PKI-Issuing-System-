package com.pki.ca.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pki.ca.*;
import com.pki.ca.service.*;
import com.pki.ca.dto.request.EnrollmentSubmissionRequest;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.*;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.cert.jcajce.*;
import org.bouncycastle.operator.jcajce.*;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.*;

public class RolloverRecoveryTest {
    private static final X500Name ROOT=new X500Name("CN=Isolated Ceremony");
    private static String certificate(KeyPair offline,int index,X500Name subject,PublicKey key) throws Exception {
        var now=java.time.Instant.now();
        var b=new JcaX509v3CertificateBuilder(ROOT,java.math.BigInteger.valueOf(100+index),
            Date.from(now.minusSeconds(60)),Date.from(now.plusSeconds(index==0?300000000:100000000)),subject,key);
        b.addExtension(Extension.basicConstraints,true,new BasicConstraints(index==0?1:0));
        b.addExtension(Extension.keyUsage,true,new KeyUsage(KeyUsage.keyCertSign|KeyUsage.cRLSign|KeyUsage.digitalSignature));
        var ext=new JcaX509ExtensionUtils();
        b.addExtension(Extension.subjectKeyIdentifier,false,ext.createSubjectKeyIdentifier(key));
        b.addExtension(Extension.authorityKeyIdentifier,false,ext.createAuthorityKeyIdentifier(offline.getPublic()));
        var out=new StringWriter();
        try(var pem=new JcaPEMWriter(out)) {
            pem.writeObject(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(offline.getPrivate())));
        }
        return out.toString();
    }

    private static ProcessBuilder isolated(Path dir,String pin,String... command) {
        var pb=new ProcessBuilder(command);
        pb.environment().put("SOFTHSM2_CONF",dir.resolve("token.conf").toString());
        pb.environment().put("PHASE6_PIN",pin);
        return pb.redirectErrorStream(true);
    }

    @Test void exercise(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        String pin=UUID.randomUUID().toString().replace("-","");
        Path store=Files.createDirectory(dir.resolve("store"));
        config(dir,store);
        String util="C:/SoftHSM2/bin/softhsm2-util.exe";
        var check=isolated(dir,pin,util,"--show-slots").start();
        var slots=new String(check.getInputStream().readAllBytes());
        assertEquals(0,check.waitFor());
        assertFalse(slots.matches("(?is).*Initialized:\\s+yes.*"));
        assertTrue(slots.matches("(?is).*Initialized:\\s+no.*"));
        assertEquals(0,isolated(dir,pin,util,"--init-token","--free","--label","Phase6","--so-pin",
            UUID.randomUUID().toString().replace("-",""),"--pin",pin).start().waitFor());
        var gen=KeyPairGenerator.getInstance("RSA");
        gen.initialize(3072);
        var offline=gen.generateKeyPair();
        Files.writeString(dir.resolve("root.pem"),certificate(offline,0,ROOT,offline.getPublic()));
        var child=child(dir,pin,"roll");
        try {
            for(int i=1;i<=2;i++) {
                var file=dir.resolve("request"+i);
                for(int j=0;j<2400 && child.isAlive() && !Files.exists(file);j++) Thread.sleep(100);
                assertTrue(Files.exists(file),"CSR missing");
                try(var parser=new org.bouncycastle.openssl.PEMParser(Files.newBufferedReader(file))) {
                    var req=new org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequest(
                        (org.bouncycastle.pkcs.PKCS10CertificationRequest)parser.readObject());
                    assertEquals(new X500Name("CN=Issuer"+i),req.getSubject());
                    assertTrue(req.isSignatureValid(new JcaContentVerifierProviderBuilder().build(req.getPublicKey())));
                    Files.writeString(dir.resolve("signed"),certificate(offline,i,req.getSubject(),req.getPublicKey()));
                    Files.move(dir.resolve("signed"),dir.resolve("issuer"+i+".pem"));
                }
            }
            assertTrue(child.waitFor(240,TimeUnit.SECONDS));
            assertEquals(0,child.exitValue());
            child=child(dir,pin,"resume");
            assertTrue(child.waitFor(240,TimeUnit.SECONDS));
            assertEquals(0,child.exitValue());
        } finally { if(child.isAlive()) child.destroyForcibly().waitFor(); }
        System.setProperty("pki.recovery.root",dir.toString());
        try { recover(dir,pin,store); }
        finally { System.clearProperty("pki.recovery.root"); }
    }

    private static void config(Path dir,Path store) throws Exception {
        Files.writeString(dir.resolve("token.conf"),"directories.tokendir = "+store.toString().replace('\\','/')+
            "\nobjectstore.backend = file\nlog.level = ERROR\n");
    }

    private static Process child(Path dir,String pin,String mode) throws Exception {
        return isolated(dir,pin,Path.of(System.getProperty("java.home"),"bin","java.exe").toString(),
            "-Xmx384m","-cp",System.getProperty("surefire.test.class.path",System.getProperty("java.class.path")),
            RolloverRecoveryTest.class.getName(),dir.toString(),mode).redirectOutput(
            Path.of("target","ceremony-"+mode+".log").toFile()).start();
    }

    private static void recover(Path dir,String pin,Path store) throws Exception {
        var monitor=new org.springframework.jdbc.core.JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
            MySqlSupport.url("pki_roll"),"pki_test",MySqlSupport.password()));
        var utc=java.time.Clock.systemUTC();
        assertTrue(com.pki.ca.ops.Operations.backupOverdue(com.pki.ca.ops.Operations.backupAge(
            monitor,java.time.LocalDateTime.now(utc)),24));
        var vault=Files.createDirectory(dir.resolve("vault"));
        var dest=dir.resolve("restored");
        for(var file:List.of("db.key","store.key")) {
            var key=new byte[32];
            new SecureRandom().nextBytes(key);
            Files.write(dir.resolve(file),key);
        }
        var dk=dir.resolve("db.key").toString();
        var tk=dir.resolve("store.key").toString();
        String anchor;
        var output=System.out;
        var result=new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(result));
            RecoveryVault.main(new String[]{"backup","pki_roll",vault.toString(),store.toString(),dk,tk});
            anchor=result.toString().trim().lines().reduce((a,b)->b).orElseThrow();
        } finally { System.setOut(output); }
        assertTrue(anchor.matches("[a-f0-9-]{36}/[a-f0-9]{64}"));
        var restore=new String[]{"restore","pki_restore",vault.toString(),dest.toString(),dk,tk,"old/"+anchor.split("/")[1]};
        assertThrows(IllegalStateException.class,()->RecoveryVault.main(restore));
        restore[6]=anchor;
        var archive=vault.resolve("database.gcm");
        var wrong=restore.clone();
        wrong[4]=tk;
        wrong[5]=dk;
        assertThrows(javax.crypto.AEADBadTagException.class,()->RecoveryVault.main(wrong));
        var bytes=Files.readAllBytes(archive);
        bytes[42]^=1;
        Files.write(archive,bytes);
        assertThrows(javax.crypto.AEADBadTagException.class,()->RecoveryVault.main(restore));
        String[] verify={"verify","pki_roll",vault.toString(),store.toString(),dk,tk,anchor};
        assertThrows(javax.crypto.AEADBadTagException.class,()->RecoveryVault.main(verify));
        var source=new org.springframework.jdbc.core.JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
            MySqlSupport.url("pki_roll"),"pki_test",MySqlSupport.password()));
        assertEquals("INVALID",source.queryForObject("select result from ops_backup",String.class));
        evidence("altered AES-GCM archive rejected, source inventory INVALID");
        bytes[42]^=1;
        Files.write(archive,bytes);
        RecoveryVault.main(verify);
        var verified=source.queryForObject("select verified_at from ops_backup where result='VERIFIED'",java.time.LocalDateTime.class);
        assertNotNull(verified);
        long age=com.pki.ca.ops.Operations.backupAge(source,java.time.LocalDateTime.now(utc));
        assertFalse(com.pki.ca.ops.Operations.backupOverdue(age,24));
        long later=com.pki.ca.ops.Operations.backupAge(source,verified.plusHours(25));
        assertTrue(com.pki.ca.ops.Operations.backupOverdue(later,24));
        System.out.println("BACKUP91 verifiedUTC="+verified+" ageSeconds="+age+" overdue=false");
        assertFalse(Files.exists(dest));
        long started=System.nanoTime();
        RecoveryVault.main(restore);
        var db=new org.springframework.jdbc.core.JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
            MySqlSupport.url("pki_restore"),"pki_test",MySqlSupport.password()));
        assertThrows(IllegalStateException.class,()->new RecoveryGate(db));
        db.update("update crl_sequences set last_crl_number=0 where ca_id=1");
        String rootHash=AuthorityLifecycle.fingerprint(Files.readString(dir.resolve("root.pem")));
        assertThrows(IllegalStateException.class,()->RecoveryVault.main(new String[]{
            "release","pki_restore",vault.toString(),dest.toString(),anchor,rootHash}));
        assertThrows(IllegalStateException.class,()->new RecoveryGate(db));
        db.update("update crl_sequences set last_crl_number=1 where ca_id=1");
        config(dir,dest);
        var pb=isolated(dir,pin,Path.of(System.getProperty("java.home"),"bin","java.exe").toString(),"-cp",
            System.getProperty("surefire.test.class.path",System.getProperty("java.class.path")),RecoveryVault.class.getName(),
            "release","pki_restore",vault.toString(),dest.toString(),anchor,
            AuthorityLifecycle.fingerprint(Files.readString(dir.resolve("root.pem"))));
        pb.environment().put("RECOVERY_LIBRARY","C:/SoftHSM2/lib/softhsm2-x64.dll");
        pb.environment().put("PKI_RECOVERY_ROOT",dir.toString());
        pb.environment().put("RECOVERY_SLOT","0");
        pb.environment().put("RECOVERY_PIN",pin);
        assertEquals(0,pb.redirectOutput(Path.of("target","release.log").toFile()).start().waitFor());
        new RecoveryGate(db);
        assertEquals("RESTORED",db.queryForObject("select result from ops_backup",String.class));
        assertEquals(1,db.queryForObject("select count(*) from ops_exercise where outcome='VERIFIED'",Integer.class));
        var p=child(dir,pin,"restart");
        assertEquals(0,p.waitFor());
        Files.writeString(Path.of("target","recovery-time.txt"),TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started)+" ms");
    }

    public static void main(String[] args) throws Exception {
        try { exerciseChild(Path.of(args[0]),args[1]); }
        catch(Throwable failure) { failure.printStackTrace(); System.exit(1); }
    }

    private static void exerciseChild(Path dir,String mode) throws Exception {
        String root=Files.readString(dir.resolve("root.pem"));
        var tools=new LiveInteropTest();
        tools.dir=dir;
        try(var app=(ServletWebServerApplicationContext)new SpringApplicationBuilder(PkiIssuingCaApplication.class)
            .profiles("test").run("--server.address=127.0.0.1","--server.port=0",
                "--spring.datasource.url="+MySqlSupport.url(mode.equals("restart")?"pki_restore":"pki_roll"),"--spring.datasource.username=pki_test",
                "--spring.datasource.password="+MySqlSupport.password(),"--spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
                "--spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect","--app.hsm.enabled=true",
                "--app.hsm.provider-name=PhaseSix","--app.ca.auto-bootstrap.enabled=false",
                "--app.hsm.slot-list-index=0","--app.hsm.pin="+System.getenv("PHASE6_PIN"),
                "--app.ca.trusted-root-sha256="+AuthorityLifecycle.fingerprint(root),
                "--app.ops.cooldown-seconds=0","--app.ops.timeout-ms=10000","--app.crl.enabled=false","--app.publication.origin=https://issuer.example.org")) {
            tools.base="http://127.0.0.1:"+app.getWebServer().getPort()+"/api/v1/";
            var mvc=MockMvcBuilders.webAppContextSetup(app).apply(springSecurity()).build();
            app.getBeanFactory().registerSingleton("auditMockMvc",mvc);
            var fixture=new EnrollmentWorkflowIntegrationTest();
            app.getAutowireCapableBeanFactory().autowireBean(fixture);
            fixture.prepareUsers();
            var json=app.getBean(ObjectMapper.class);
            var statusService=app.getBean(StatusService.class);
            var factory=CertificateFactory.getInstance("X.509");
            var admin=fixture.ceremonyAdmin();
            if(!mode.equals("restart")) {
                for(int i=mode.equals("resume")?2:1;i<=2;i++) {
                    if(mode.equals("roll")) {
                    var payload=json.writeValueAsString(Map.of("algorithm","RSA-3072","subjectDn","CN=Issuer"+i,"caName","Issuer"+i));
                    var generated=new java.util.concurrent.atomic.AtomicReference<String>();
                    race(()->{
                        var init=mvc.perform(post("/api/v1/ca/init").header("Authorization","Bearer "+admin)
                            .contentType("application/json").content(payload)).andReturn().getResponse();
                        if(init.getStatus()==201) generated.set(init.getContentAsString());
                        return init.getStatus();
                    },201);
                    var response=json.readTree(generated.get());
                    assertEquals(i,response.get("caId").asInt());
                    Files.writeString(dir.resolve("request"),response.get("caCsrPem").asText());
                    Files.move(dir.resolve("request"),dir.resolve("request"+i));
                    if(i==2) return; // Stop with a committed pending CSR, before the offline import.
                    } else {
                        var exported=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/issuers/2/csr")
                            .header("Authorization","Bearer "+admin)).andExpect(status().isOk()).andReturn();
                        assertEquals(Files.readString(dir.resolve("request2")),exported.getResponse().getContentAsString());
                    }
                    Path pem=dir.resolve("issuer"+i+".pem");
                    for(int j=0;j<300 && !Files.exists(pem);j++) Thread.sleep(100);
                    var cert=Files.readString(pem);
                    mvc.perform(post("/api/v1/ca/import-cert").header("Authorization","Bearer "+admin)
                        .contentType("application/json").content(json.writeValueAsString(Map.of("caId",i,
                        "certificatePem",cert,"rootCertificatePem",root)))).andExpect(status().isOk());
                    var approval=json.writeValueAsString(Map.of("fingerprint",AuthorityLifecycle.fingerprint(cert)));
                    String url="/api/v1/issuers/"+i+"/activate";
                    mvc.perform(post(url).header("Authorization","Bearer "+admin).contentType("application/json").content(approval))
                        .andExpect(status().isForbidden());
                    mvc.perform(post(url).header("Authorization","Bearer "+fixture.tokenEndEntityA)
                        .contentType("application/json").content(approval)).andExpect(status().isForbidden());
                    race(()->mvc.perform(post(url).header("Authorization","Bearer "+fixture.tokenSecurityOfficer)
                        .contentType("application/json").content(approval)).andReturn().getResponse().getStatus(),200);
                    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/issuers")
                        .header("Authorization","Bearer "+admin)).andExpect(status().isOk());
                    issue(dir,fixture,json,mvc,tools,i);
                    tools.openssl(0,"verify","-CAfile","root.pem","-untrusted","issuer"+i+".pem","leaf"+i+".pem");
                }
                mvc.perform(post("/api/v1/issuers/1/retire").header("Authorization","Bearer "+fixture.tokenSecurityOfficer))
                    .andExpect(status().isConflict());
                for(int i=1;i<=2;i++) {
                    var serial=Files.readString(dir.resolve("serial"+i));
                    mvc.perform(post("/api/v1/certificates/"+serial+"/revoke").header("Authorization","Bearer "+fixture.tokenSecurityOfficer)
                        .contentType("application/json").content("{\"reason\":\"KEY_COMPROMISE\",\"justification\":\"Controlled verification\"}"))
                        .andExpect(status().isOk());
                    if(i==2) outage(app,fixture,mvc,json);
                    assertTrue(statusService.refreshIssuer(i)>0);
                    if(i==2) {
                        app.getBean(com.pki.ca.ops.Operations.class).refresh();
                        assertNotNull(statusService.current(2));
                        evidence("successor CRL published and verified");
                    }
                }
            }
            for(int i=1;i<=2;i++) {
                var issuer=LeafIdentity.parse(Files.readString(dir.resolve("issuer"+i+".pem")));
                assertArrayEquals(issuer.getEncoded(),tools.get("issuers/"+i+"/issuer.der"));
                var leaf=LeafIdentity.parse(Files.readString(dir.resolve("leaf"+i+".pem")));
                var params=new PKIXParameters(Set.of(new TrustAnchor(LeafIdentity.parse(root),null)));
                params.setRevocationEnabled(false);
                CertPathValidator.getInstance("PKIX").validate(factory.generateCertPath(List.of(leaf,issuer)),params);
                var der=tools.get("issuers/"+i+"/crl/current");
                if(i==1) assertArrayEquals(der,tools.get("crl/current"));
                var crl=(X509CRL)factory.generateCRL(new ByteArrayInputStream(der));
                crl.verify(issuer.getPublicKey());
                assertTrue(crl.isRevoked(leaf));
                assertNull(crl.getRevokedCertificate(LeafIdentity.parse(Files.readString(dir.resolve("leaf"+(3-i)+".pem"))).getSerialNumber()));
                var output=tools.openssl(0,"ocsp","-issuer","issuer"+i+".pem","-cert","leaf"+i+".pem","-no_nonce","-url",tools.base+"ocsp",
                    "-CAfile","root.pem","-verify_other","issuer"+i+".pem","-validity_period","30");
                assertTrue(output.contains("Response verify OK") && output.contains("leaf"+i+".pem: revoked"));
            }
            if(mode.equals("restart")) {
                assertEquals(2,statusService.generate("recovery-check"));
                issue(dir,fixture,json,mvc,tools,3);
                tools.openssl(0,"verify","-CAfile","root.pem","-untrusted","issuer2.pem","leaf3.pem");
                auditExercise(app,dir);
                mvc.perform(post("/api/v1/issuers/2/compromise").header("Authorization","Bearer "+fixture.tokenSecurityOfficer)
                    .contentType("application/json").content("{\"reason\":\"Recovery drill\"}")).andExpect(status().isOk());
                assertThrows(RuntimeException.class,()->statusService.generate("denied"));
                assertThrows(RuntimeException.class,()->statusService.current(2));
                assertThrows(RuntimeException.class,()->app.getBean(CaAuthorityService.class).getActiveCa());
            }
        }
    }

    private static void evidence(String text) {
        System.out.println(java.time.Instant.now()+" DRILL "+text);
    }

    static void outage(ServletWebServerApplicationContext app,EnrollmentWorkflowIntegrationTest fixture,
            org.springframework.test.web.servlet.MockMvc mvc,ObjectMapper json) throws Exception {
        var ops=app.getBean(com.pki.ca.ops.Operations.class);
        var db=app.getBean(org.springframework.jdbc.core.JdbcTemplate.class);
        var token=app.getBean(com.pki.ca.crypto.Pkcs11HsmAdapter.class);
        var publication=app.getBean(StatusService.class);
        ops.refresh();
        assertEquals(true,ops.snapshot().get("ready"));
        assertEquals(2,db.queryForObject("select count(*) from certificates",Integer.class));
        evidence("issuance ready, two leaves issued, revoked successor pending publication");
        var csr=fixture.createCsrPem(2048,"CN=outage.internal.corp","outage.internal.corp");
        var result=mvc.perform(post("/api/v1/enrollment/requests").header("Authorization","Bearer "+fixture.tokenEndEntityA)
            .contentType("application/json").content(json.writeValueAsString(new EnrollmentSubmissionRequest("TLS_SERVER",30,csr))))
            .andExpect(status().isCreated()).andReturn();
        long id=json.readTree(result.getResponse().getContentAsString()).get("requestId").asLong();
        mvc.perform(post("/api/v1/ra/requests/"+id+"/approve").header("Authorization","Bearer "+fixture.tokenRaOperator1)
            .contentType("application/json").content("{\"comments\":\"Identity verified\",\"comment\":\"Identity verified\"}"))
            .andExpect(status().isOk());
        token.logout();
        try {
            ops.refresh();
            assertEquals(false,ops.snapshot().get("ready"));
            mvc.perform(post("/api/v1/ca/requests/"+id+"/issue").header("Authorization","Bearer "+fixture.tokenRaOperator1))
                .andExpect(status().isServiceUnavailable());
            assertEquals(2,db.queryForObject("select count(*) from certificates",Integer.class));
            assertThrows(Exception.class,()->publication.generate("exercise"));
            ops.refresh();
            var alert=db.queryForObject("select id from ops_alert where active_source='HSM_UNAVAILABLE'",Long.class);
            String route="/api/v1/operations/alerts/"+alert+"/acknowledge";
            mvc.perform(post(route).header("Authorization","Bearer "+fixture.tokenEndEntityA)).andExpect(status().isForbidden());
            mvc.perform(post(route).header("Authorization","Bearer "+fixture.tokenSecurityOfficer)).andExpect(status().isOk());
            ops.refresh();
            assertEquals("ACKNOWLEDGED",db.queryForObject("select state from ops_alert where id=?",String.class,alert));
            assertEquals(1,db.queryForObject("select count(*) from ops_alert where source='HSM_UNAVAILABLE'",Integer.class));
            for(var condition:List.of("CRL_STALE","CRL_PUBLICATION","OCSP_FAILURE"))
                assertEquals(1,db.queryForObject("select count(*) from ops_alert where active_source=?",Integer.class,condition));
            evidence("token logged out, ready=false, issue HTTP 503, no new leaf, CRL failure, stale CRL, OCSP unavailable, forbidden ack 403, officer ack retained");
        } finally { token.initialize(); }
        // A scheduled probe can still hold admission when the token returns.
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
        do {
            ops.refresh();
            if(Boolean.TRUE.equals(ops.snapshot().get("ready"))) break;
            Thread.sleep(250);
        } while(System.nanoTime()<deadline);
        assertEquals(true,ops.snapshot().get("ready"),"Readiness did not recover after token initialization");
        assertEquals("RESOLVED",db.queryForObject("select state from ops_alert where source='HSM_UNAVAILABLE'",String.class));
        evidence("same token authenticated, readiness restored, HSM alert resolved");
    }

    static void auditExercise(ServletWebServerApplicationContext app,Path dir) throws Exception {
        var db=app.getBean(org.springframework.jdbc.core.JdbcTemplate.class);
        var folder=Files.createTempDirectory("independent-seals-");
        var key=new byte[32];
        new SecureRandom().nextBytes(key);
        var keyFile=Files.write(dir.resolve("audit.key"),key);
        var store=new com.pki.ca.ops.AuditCustody(db,folder,"drill",key,1,java.time.Duration.ofDays(1));
        var seal=store.seal(0);
        var file=folder.resolve("drill-1.seal");
        try {
            var env=app.getEnvironment();
            env.getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("drill",Map.of(
                "PKI_AUDIT_DIR",folder.toString(),"PKI_SYSTEM_ID","drill","PKI_AUDIT_KEY_FILE",keyFile.toString(),"PKI_AUDIT_MIN_SEQUENCE","1")));
            var saved=Files.readString(file);
            Files.writeString(file,saved+"!");
            var ops=app.getBean(com.pki.ca.ops.Operations.class);
            ops.refresh();
            assertEquals("FAILED",ops.snapshot().get("audit"));
            assertEquals(false,ops.snapshot().get("ready"));
            assertThrows(IllegalStateException.class,()->app.getBean(StatusService.class).generate("drill"));
            Files.writeString(file,saved);
            assertEquals(seal.digest(),store.verify().digest());
            ops.refresh();
            assertEquals(true,ops.snapshot().get("ready"));
            evidence("independent seal modified, readiness and CRL signing blocked, original authenticated seal restored, ready=true");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(folder);
        }
    }

    static void race(java.util.concurrent.Callable<Integer> call,int success) throws Exception {
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var gate=new java.util.concurrent.CyclicBarrier(2);
            java.util.concurrent.Callable<Integer> op=()->{ gate.await(15,TimeUnit.SECONDS); return call.call(); };
            var a=pool.submit(op);
            var b=pool.submit(op);
            assertEquals(Set.of(success,409),Set.of(a.get(),b.get()));
        }
    }

    static void issue(Path dir,EnrollmentWorkflowIntegrationTest fixture,ObjectMapper json,
            org.springframework.test.web.servlet.MockMvc mvc,LiveInteropTest tools,int i) throws Exception {
        var dns="roll"+i+".internal.corp";
        var csr=fixture.createCsrPem(2048,"CN="+dns,dns);
        var result=mvc.perform(post("/api/v1/enrollment/requests").header("Authorization","Bearer "+fixture.tokenEndEntityA)
            .contentType("application/json").content(json.writeValueAsString(new EnrollmentSubmissionRequest("TLS_SERVER",30,csr))))
            .andExpect(status().isCreated()).andReturn();
        var serial=fixture.approveAndIssue(json.readTree(result.getResponse().getContentAsString()).get("requestId").asLong());
        Files.writeString(dir.resolve("serial"+i),serial);
        Files.write(dir.resolve("leaf"+i+".pem"),tools.get("certificates/"+serial+"/download?format=pem"));
    }
}
