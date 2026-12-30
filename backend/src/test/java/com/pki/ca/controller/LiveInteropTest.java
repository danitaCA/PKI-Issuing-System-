package com.pki.ca.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pki.ca.MySqlSupport;
import com.pki.ca.PkiIssuingCaApplication;
import com.pki.ca.crypto.Pkcs11HsmAdapter;
import com.pki.ca.dto.request.EnrollmentSubmissionRequest;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.cert.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.*;

class LiveInteropTest {
    Path dir=Path.of("target","interop").toAbsolutePath();
    private final HttpClient client=HttpClient.newHttpClient();

    @org.junit.jupiter.api.AfterEach
    void closeHttpClient() {
        client.close();
    }
    String base;
    private final String origin="https://issuer.example.org";

    ServletWebServerApplicationContext start(boolean bootstrap) {
        var app=(ServletWebServerApplicationContext)new SpringApplicationBuilder(PkiIssuingCaApplication.class)
            .profiles("test").run("--server.address=127.0.0.1","--server.port=0","--spring.datasource.hikari.connection-timeout=3000",
                "--spring.datasource.url="+MySqlSupport.url("pki_live"),"--spring.datasource.username=pki_test",
                "--spring.datasource.password="+MySqlSupport.password(),"--spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
                "--spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect","--app.hsm.enabled=true",
                "--app.hsm.provider-name=SoftHSM-Interop","--app.ca.auto-bootstrap.enabled="+bootstrap,
                "--app.crl.enabled=true","--app.crl.poll-ms=1000","--app.publication.origin="+origin);
        base="http://127.0.0.1:"+app.getWebServer().getPort()+"/api/v1/";
        assertTrue(app.getBean(Pkcs11HsmAdapter.class).isHsmAvailable());
        return app;
    }

    byte[] get(String route) throws Exception {
        var response=client.send(HttpRequest.newBuilder(URI.create(base+route)).GET().build(),HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200,response.statusCode(),route);
        return response.body();
    }

    String openssl(int expected,String... args) throws Exception {
        var command=new ArrayList<String>();
        command.add(System.getenv().getOrDefault("PKI_OPENSSL",File.separatorChar=='\\' ?
                "C:/Program Files/Git/usr/bin/openssl.exe":"openssl"));
        command.addAll(Arrays.asList(args));
        var p=new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).start();
        if (!p.waitFor(45,TimeUnit.SECONDS)) { p.destroyForcibly(); fail("OpenSSL timeout"); }
        var output=new String(p.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
        String line="openssl "+String.join(" ",args)+"\n"+output+"exit="+p.exitValue()+"\n";
        Files.writeString(dir.resolve("verification.txt"),line,StandardOpenOption.APPEND,StandardOpenOption.CREATE);
        System.out.println(line);
        assertEquals(expected,p.exitValue(),output);
        return output;
    }

    private void ocsp(String status) throws Exception {
        var output=openssl(0,"ocsp","-issuer","issuer.pem","-cert","leaf.pem","-no_nonce","-url",base+"ocsp",
            "-CAfile","root.pem","-verify_other","issuer.pem","-validity_period","30");
        assertTrue(output.contains("Response verify OK") && output.contains("leaf.pem: "+status));
    }

    @Test void liveRevocationAndRestart() throws Exception {
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("verification.txt"),"PKI interoperability\n");
        var factory=CertificateFactory.getInstance("X.509");
        byte[] issuerBytes;
        byte[] published;
        try (var app=start(true)) {
            var mvc=MockMvcBuilders.webAppContextSetup(app).apply(springSecurity()).build();
            app.getBeanFactory().registerSingleton("auditMockMvc",mvc);
            var fixture=new EnrollmentWorkflowIntegrationTest();
            app.getAutowireCapableBeanFactory().autowireBean(fixture);
            fixture.setUp();
            var json=app.getBean(ObjectMapper.class);
            var csr=fixture.createCsrPem(2048,"CN=live.internal.corp","live.internal.corp");
            var result=mvc.perform(post("/api/v1/enrollment/requests").header("Authorization","Bearer "+fixture.tokenEndEntityA)
                .contentType("application/json").content(json.writeValueAsString(new EnrollmentSubmissionRequest("TLS_SERVER",30,csr))))
                .andExpect(status().isCreated()).andReturn();
            var serial=fixture.approveAndIssue(json.readTree(result.getResponse().getContentAsString()).get("requestId").asLong());
            var leafPem=get("certificates/"+serial+"/download?format=pem");
            Files.write(dir.resolve("leaf.pem"),leafPem);
            var leaf=(X509Certificate)factory.generateCertificate(new ByteArrayInputStream(leafPem));
            issuerBytes=get("ca/issuer.der");
            var issuer=(X509Certificate)factory.generateCertificate(new ByteArrayInputStream(issuerBytes));
            var chain=new ArrayList<>(factory.generateCertificates(new ByteArrayInputStream(get("ca/chain"))));
            assertEquals(2,chain.size());
            assertEquals(issuer,chain.getFirst());
            var root=(X509Certificate)chain.getLast();
            String validation="/api/v1/validation/verify-cert";
            String body=json.writeValueAsString(Map.of("certificatePem",new String(leafPem,java.nio.charset.StandardCharsets.US_ASCII),
                "expectedDns","live.internal.corp"));
            var valid=mvc.perform(post(validation).contentType("application/json").content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertEquals("VALID",json.readTree(valid).path("result").asText(),valid);
            var mismatch=mvc.perform(post(validation).contentType("application/json").content(body.replace("live.internal.corp","other.internal.corp")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertEquals("IDENTITY_MISMATCH",json.readTree(mismatch).path("reason").asText());
            byte[] damaged=leaf.getEncoded();
            damaged[damaged.length-1]^=1;
            var rejected=mvc.perform(post(validation).contentType("application/pkix-cert").content(damaged))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertEquals("UNTRUSTED_PATH",json.readTree(rejected).path("reason").asText());
            mvc.perform(post(validation).contentType("application/pkix-cert").content(new byte[16385])).andExpect(status().is(413));
            var invalid=mvc.perform(post(validation).contentType("application/pkix-cert").content(issuer.getEncoded()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertEquals("KEY_USAGE",json.readTree(invalid).path("reason").asText());
            var pem=new com.pki.ca.service.CertificateBuilderService(app.getBean(Pkcs11HsmAdapter.class));
            Files.writeString(dir.resolve("issuer.pem"),pem.convertToPem(issuer));
            Files.writeString(dir.resolve("root.pem"),pem.convertToPem(root));
            var path=factory.generateCertPath(List.of(leaf,issuer));
            var validator=CertPathValidator.getInstance("PKIX");
            var params=new PKIXParameters(Set.of(new TrustAnchor(root,null)));
            params.setRevocationEnabled(false);
            validator.validate(path,params);
            openssl(0,"verify","-CAfile","root.pem","-untrusted","issuer.pem","leaf.pem");
            var text=openssl(0,"x509","-in","leaf.pem","-noout","-ext","authorityInfoAccess,crlDistributionPoints,authorityKeyIdentifier,subjectKeyIdentifier");
            for (var route: List.of("ocsp","ca/issuer.der","crl/current")) assertTrue(text.contains(origin+"/api/v1/"+route));
            for (var oid: List.of("2.5.29.35","2.5.29.14")) assertNotNull(leaf.getExtensionValue(oid));
            ocsp("good");
            long started=System.nanoTime();
            mvc.perform(post("/api/v1/certificates/"+serial+"/revoke").header("Authorization","Bearer "+fixture.tokenSecurityOfficer)
                .contentType("application/json").content("{\"reason\":\"KEY_COMPROMISE\",\"justification\":\"Controlled verification\"}"))
                .andExpect(status().isOk());
            X509CRL crl;
            do {
                assertTrue(System.nanoTime()-started<TimeUnit.SECONDS.toNanos(30),"Propagation exceeded 30 seconds");
                Thread.sleep(250);
                var response=client.send(HttpRequest.newBuilder(URI.create(base+"crl/current")).GET().build(),HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode()==503) continue;
                assertEquals(200,response.statusCode());
                published=response.body();
                crl=(X509CRL)factory.generateCRL(new ByteArrayInputStream(published));
                if (crl.isRevoked(leaf)) break;
            } while (true);
            long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started);
            Files.writeString(dir.resolve("verification.txt"),"Propagation "+elapsed+" ms, serial "+serial+"\n",StandardOpenOption.APPEND);
            assertTrue(elapsed<=30000);
            crl.verify(issuer.getPublicKey());
            var revokedResult=mvc.perform(post(validation).contentType("application/pkix-cert").content(leaf.getEncoded()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertEquals("REVOKED",json.readTree(revokedResult).path("reason").asText());
            assertEquals(CRLReason.KEY_COMPROMISE,crl.getRevokedCertificate(leaf).getRevocationReason());
            Files.write(dir.resolve("issuer.crl"),published);
            openssl(0,"crl","-inform","DER","-in","issuer.crl","-CAfile","issuer.pem","-verify","-out","crl.pem");
            ocsp("revoked");
            assertTrue(openssl(2,"verify","-CAfile","root.pem","-untrusted","issuer.pem","-crl_check","-CRLfile","crl.pem","leaf.pem").contains("certificate revoked"));
            var check=(PKIXRevocationChecker)validator.getRevocationChecker();
            check.setOptions(Set.of(PKIXRevocationChecker.Option.PREFER_CRLS,PKIXRevocationChecker.Option.NO_FALLBACK,PKIXRevocationChecker.Option.ONLY_END_ENTITY));
            params.addCertPathChecker(check);
            params.addCertStore(CertStore.getInstance("Collection",new CollectionCertStoreParameters(List.of(crl))));
            var failure=assertThrows(CertPathValidatorException.class,()->validator.validate(path,params));
            assertEquals(CertPathValidatorException.BasicReason.REVOKED,failure.getReason());
        }
        try (var restarted=start(false)) {
            assertArrayEquals(issuerBytes,get("ca/issuer.der"));
            assertArrayEquals(published,get("crl/current"));
            ocsp("revoked");
            Files.writeString(dir.resolve("verification.txt"),"Application context restarted. Issuer and CRL unchanged.\n",StandardOpenOption.APPEND);
        }
    }
}
