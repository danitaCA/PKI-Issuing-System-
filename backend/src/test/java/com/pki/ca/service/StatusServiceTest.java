package com.pki.ca.service;

import com.pki.ca.crypto.SoftwareCryptoProvider;
import com.pki.ca.entity.CaAuthority;
import java.math.BigInteger;
import java.security.*;
import java.time.*;
import java.util.*;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.*;
import org.bouncycastle.cert.*;
import org.bouncycastle.cert.jcajce.*;
import org.bouncycastle.cert.ocsp.*;
import org.bouncycastle.operator.jcajce.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class StatusServiceTest {
    JdbcTemplate db;
    StatusService service;
    CaAuthority ca;
    KeyPair keys;
    X509CertificateHolder issuer;
    Instant time = Instant.parse("2026-01-01T00:00:00Z");

    @BeforeEach void setup() throws Exception {
        var software = new SoftwareCryptoProvider();
        keys = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        software.registerKey("issuer",keys);
        initialize(software,"issuer",keys);
    }

    public static void verifyToken(com.pki.ca.crypto.Pkcs11HsmAdapter token, String alias, KeyPair pair) throws Exception {
        var test = new StatusServiceTest();
        test.initialize(token,alias,pair);
        assertEquals(1,test.service.generate("test"));
        var crl = new X509CRLHolder(test.service.current());
        assertTrue(crl.isSignatureValid(new JcaContentVerifierProviderBuilder().build(pair.getPublic())));
        test.prepareOcsp();
        assertInstanceOf(RevokedStatus.class,test.status(1));
        assertInstanceOf(UnknownStatus.class,test.status(3));
    }

    private void initialize(com.pki.ca.crypto.CryptoProvider crypto,String alias,KeyPair pair) throws Exception {
        keys = pair;
        Security.addProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider());
        db = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1"));
        db.execute("create table ca_authorities(id bigint,status varchar)");
        db.execute("insert into ca_authorities values(1,'ACTIVE')");
        db.execute("create table audit_events(event_type varchar,principal_username varchar,resource_type varchar,resource_id varchar,outcome varchar,created_at timestamp)");
        db.execute("create table crl_sequences(ca_id bigint primary key,last_crl_number bigint,updated_at timestamp)");
        db.execute("create table crl_records(ca_id bigint,crl_number bigint,this_update timestamp,next_update timestamp,revoked_entries_count int,crl_der_bytes blob,crl_pem clob,signature_algorithm varchar,generated_by varchar,created_at timestamp)");
        db.execute("create table revocation_records(id int,ca_id bigint,serial_number varchar,revocation_date timestamp,crl_reason_code int)");
        db.execute("insert into revocation_records values(1,1,'00000000000000000000000000000001','2025-12-31',1)");

        var builder = new CertificateBuilderService(crypto);

        var b = new JcaX509v3CertificateBuilder(new X500Name("CN=Test Root"),BigInteger.TEN,
            Date.from(time.minusSeconds(86400)),Date.from(time.plusSeconds(999999)),new X500Name("CN=Issuer"),keys.getPublic());
        b.addExtension(Extension.basicConstraints,true,new BasicConstraints(0));
        b.addExtension(Extension.keyUsage,true,new KeyUsage(KeyUsage.cRLSign|KeyUsage.keyCertSign|KeyUsage.digitalSignature));
        issuer = b.build(crypto.createContentSigner(alias,"SHA256withRSA"));
        ca = new CaAuthority();
        ca.setId(1L);
        ca.setCertificatePem(builder.convertToPem(issuer));
        ca.setHsmKeyAlias(alias);
        var authorities = mock(CaAuthorityService.class);
        when(authorities.getActiveCa()).thenReturn(ca);
        when(authorities.legacy()).thenReturn(ca);
        when(authorities.servingIssuers()).thenReturn(java.util.List.of(ca));
        service = new StatusService(db,authorities,crypto,builder,Clock.fixed(time,ZoneOffset.UTC));
    }

    private byte[] query(BigInteger serial) throws Exception {
        var digest = new JcaDigestCalculatorProviderBuilder().build().get(CertificateID.HASH_SHA1);
        var id = new CertificateID(digest,issuer,serial);
        return new OCSPReqBuilder().addRequest(id).build().getEncoded();
    }

    private CertificateStatus status(int serial) throws Exception {
        var response = new OCSPResp(service.respond(query(BigInteger.valueOf(serial))));
        var signed = (BasicOCSPResp) response.getResponseObject();
        assertTrue(signed.isSignatureValid(new JcaContentVerifierProviderBuilder().build(keys.getPublic())));
        var single = signed.getResponses()[0];
        assertEquals(Date.from(time.plusSeconds(300)),single.getNextUpdate());
        return single.getCertStatus();
    }

    private void prepareOcsp() {
        db.execute("create table certificates(id int,ca_id bigint,serial_number varchar,status varchar,certificate_pem varchar,revoked_at timestamp)");
        db.execute("alter table revocation_records add certificate_id int default 1");
        db.execute("insert into certificates values(1,1,'00000000000000000000000000000001','REVOKED',null,'2025-12-31')");
    }

    @Test void malformedAndIssuerBinding() throws Exception {
        var id=new OCSPReq(query(BigInteger.ONE)).getRequestList()[0].getCertID();
        var req=new OCSPReqBuilder().addRequest(id).addRequest(id).build();
        assertEquals(1,new OCSPResp(service.respond(req.getEncoded())).getStatus());
        assertEquals(1,new OCSPResp(service.respond(new byte[16385])).getStatus());
        var nonce=new ExtensionsGenerator();
        nonce.addExtension(org.bouncycastle.asn1.ocsp.OCSPObjectIdentifiers.id_pkix_ocsp_nonce,false,
            new org.bouncycastle.asn1.DEROctetString(new byte[16]));
        var withNonce=new OCSPReqBuilder().addRequest(id).setRequestExtensions(nonce.generate()).build();
        assertEquals(1,new OCSPResp(service.respond(withNonce.getEncoded())).getStatus());
        for (boolean name : List.of(true,false)) {
            var raw=id.toASN1Primitive();
            var hashName=id.getIssuerNameHash().clone();
            var hashKey=id.getIssuerKeyHash().clone();
            if (name) hashName[0]^=1; else hashKey[0]^=1;
            var wrong=new CertificateID(new org.bouncycastle.asn1.ocsp.CertID(raw.getHashAlgorithm(),
                new org.bouncycastle.asn1.DEROctetString(hashName),new org.bouncycastle.asn1.DEROctetString(hashKey),raw.getSerialNumber()));
            assertEquals(6,new OCSPResp(service.respond(new OCSPReqBuilder().addRequest(wrong).build().getEncoded())).getStatus());
        }
    }

    @Test void outagesDoNotClaimGood() throws Exception {
        var controller=new com.pki.ca.controller.StatusController(service,null);
        var http=new org.springframework.mock.web.MockHttpServletRequest();
        http.setContent(query(BigInteger.ONE));
        assertEquals(3,new OCSPResp(controller.ocsp(http).getBody()).getStatus());
        prepareOcsp();
        ca.setHsmKeyAlias("missing");
        var unavailable=new org.springframework.mock.web.MockHttpServletRequest();
        unavailable.setContent(query(BigInteger.ONE));
        assertEquals(3,new OCSPResp(controller.ocsp(unavailable).getBody()).getStatus());
    }

    @Test void staleAtFiveMinutes() throws Exception {
        prepareOcsp();
        var clock=mock(Clock.class);
        when(clock.instant()).thenReturn(time,time,time.plusSeconds(300));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"clock",clock);
        assertEquals(3,new OCSPResp(service.respond(query(BigInteger.ONE))).getStatus());
    }

    @Test void automaticRetryAndAudit() throws Exception {
        var clock=mock(Clock.class);
        when(clock.instant()).thenReturn(time);
        var job=new CrlPublication(service,db,clock,true,60);
        ca.setHsmKeyAlias("missing");
        job.tick();
        assertEquals("FAILED",job.health().get("lastCheck"));
        ca.setHsmKeyAlias("issuer");
        job.tick();
        assertTrue(service.history().isEmpty());
        when(clock.instant()).thenReturn(time.plusSeconds(2));
        job.tick();
        job.tick();
        assertEquals(1,service.history().size());
        assertEquals(2,db.queryForObject("select count(*) from audit_events where event_type in ('CRL_FAILED','CRL_RETRY')",Integer.class));
    }

    @Test void responder() throws Exception {
        prepareOcsp();
        var unsupported = new JcaDigestCalculatorProviderBuilder().build()
            .get(new AlgorithmIdentifier(org.bouncycastle.asn1.nist.NISTObjectIdentifiers.id_sha384));
        var request = new OCSPReqBuilder().addRequest(new CertificateID(unsupported,issuer,BigInteger.ONE)).build();
        assertEquals(1,new OCSPResp(service.respond(request.getEncoded())).getStatus());
        var leaf = new JcaX509v3CertificateBuilder(issuer.getSubject(),BigInteger.TWO,
            Date.from(time.minusSeconds(1)),Date.from(time.plusSeconds(900)),new X500Name("CN=leaf"),
            KeyPairGenerator.getInstance("RSA").generateKeyPair().getPublic()).build(
            new JcaContentSignerBuilder("SHA256withRSA").build(keys.getPrivate()));
        db.update("insert into certificates values(2,1,'00000000000000000000000000000002','ACTIVE',?,null)",
            new CertificateBuilderService(new SoftwareCryptoProvider()).convertToPem(leaf));
        assertEquals(1,((RevokedStatus)status(1)).getRevocationReason());
        assertNull(status(2));
        try (var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var ongoing=pool.submit(()->status(2));
            db.update("insert into revocation_records values(2,1,'00000000000000000000000000000002','2026-01-01',4,2)");
            var overlapping=ongoing.get();
            assertTrue(overlapping==null || overlapping instanceof RevokedStatus);
            var after=(RevokedStatus)status(2);
            assertEquals(4,after.getRevocationReason());
            assertEquals(Date.from(time),after.getRevocationTime());
        }
        assertInstanceOf(UnknownStatus.class,status(3));
        assertEquals(1,new OCSPResp(service.respond(new byte[]{1})).getStatus());
        var wrong = query(BigInteger.ONE);
        wrong[wrong.length-5] ^= 1;
        assertEquals(6,new OCSPResp(service.respond(wrong)).getStatus());
        ca.setHsmKeyAlias("missing");
        assertThrows(Exception.class,()->status(2));
    }

    @Test void concurrentPublicationAndRollback() throws Exception {
        var tx = new org.springframework.transaction.support.TransactionTemplate(
            new org.springframework.jdbc.datasource.DataSourceTransactionManager(db.getDataSource()));
        java.util.concurrent.Callable<Long> publish = () -> tx.execute(t -> {
            try { return service.generate("operator"); }
            catch (Exception e) { throw new IllegalStateException(e); }
        });
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var a = pool.submit(publish);
            var b = pool.submit(publish);
            assertEquals(Set.of(1L,2L),Set.of(a.get(),b.get()));
        }
        var before = service.current();
        db.execute("drop table audit_events");
        assertThrows(IllegalStateException.class,publish::call);
        assertArrayEquals(before,service.current());
        assertEquals(2,service.history().size());
        db.execute("update crl_records set next_update='2026-01-01'");
        assertThrows(Exception.class,service::current);
    }

    @Test void expiredPublicationCannotBeServed() throws Exception {
        service.generate("operator");
        assertNotNull(service.current());
        var current=new org.bouncycastle.cert.X509CRLHolder(service.current());
        var expiry=current.getNextUpdate().toInstant();
        org.springframework.test.util.ReflectionTestUtils.setField(service,"clock",Clock.fixed(expiry,ZoneOffset.UTC));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,service::current);
    }

    @Test void fullCrl() throws Exception {
        assertEquals(1,service.generate("operator"));
        assertEquals(2,service.generate("operator"));
        var crl = new X509CRLHolder(service.current());
        assertEquals(issuer.getSubject(),crl.getIssuer());
        assertEquals(BigInteger.TWO,CRLNumber.getInstance(crl.getExtension(Extension.cRLNumber).getParsedValue()).getCRLNumber());
        assertTrue(crl.isSignatureValid(new JcaContentVerifierProviderBuilder().build(keys.getPublic())));
        var entry = crl.getRevokedCertificate(BigInteger.ONE);
        assertEquals(Date.from(time.minusSeconds(86400)),entry.getRevocationDate());
        assertEquals(BigInteger.ONE,CRLReason.getInstance(entry.getExtension(Extension.reasonCode).getParsedValue()).getValue());
        ca.setHsmKeyAlias("missing");
        assertThrows(Exception.class,()->service.generate("operator"));
        assertEquals(2,service.history().size());
        db.execute("insert into revocation_records values(2,1,'02','2026-01-01',3)");
        assertThrows(Exception.class,service::current);
    }
}
