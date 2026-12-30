package com.pki.ca.service;

import java.math.BigInteger;
import java.security.*;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.*;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.*;
import org.bouncycastle.cert.jcajce.*;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CertificateValidationTest {
    private static KeyPair pair;
    private final CaAuthorityService authorities=mock(CaAuthorityService.class);
    private final CertificateValidationService service=new CertificateValidationService(mock(JdbcTemplate.class),authorities);

    @BeforeAll static void setup() throws Exception {
        var generator=KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        pair=generator.generateKeyPair();
    }

    private X509Certificate leaf(int from,int to) throws Exception {
        var now=Instant.now();
        var builder=new JcaX509v3CertificateBuilder(new X500Name("CN=Test Issuer"),BigInteger.ONE,
            Date.from(now.plusSeconds(from)),Date.from(now.plusSeconds(to)),new X500Name("CN=Fixture"),pair.getPublic());
        builder.addExtension(Extension.basicConstraints,true,new BasicConstraints(false));
        builder.addExtension(Extension.keyUsage,true,new KeyUsage(KeyUsage.digitalSignature));
        builder.addExtension(Extension.extendedKeyUsage,false,new ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth));
        return new JcaX509CertificateConverter().getCertificate(builder.build(
            new JcaContentSignerBuilder("SHA256withRSA").build(pair.getPrivate())));
    }

    @Test void boundsAndExactEncoding() throws Exception {
        assertEquals("SIZE",service.validate(new byte[16385],null,null).reason());
        assertEquals("MALFORMED",service.validate(new byte[]{1},null,null).reason());
        var der=leaf(-60,60).getEncoded();
        assertEquals("MALFORMED",service.validate(Arrays.copyOf(der,der.length+1),null,null).reason());
        assertThrows(IllegalArgumentException.class,()->CertificateValidationService.decodePem("other"));
    }

    @Test void validityIsCheckedBeforeLocalLookup() throws Exception {
        assertEquals("EXPIRED",service.validate(leaf(-120,-60).getEncoded(),null,null).reason());
        assertEquals("NOT_YET_VALID",service.validate(leaf(60,120).getEncoded(),null,null).reason());
        verifyNoInteractions(authorities);
    }

    @Test void purposeAndIdentityAreExplicit() throws Exception {
        var der=leaf(-60,60).getEncoded();
        assertEquals("EXTENDED_KEY_USAGE",service.validate(der,"TLS_CLIENT",null).reason());
        assertEquals("IDENTITY_MISMATCH",service.validate(der,null,"example.org").reason());
        assertEquals("BAD_IDENTITY",service.validate(der,null,"").reason());
    }

    @Test void missingTrustAndUnavailableRepositoryCannotValidate() throws Exception {
        var der=leaf(-60,60).getEncoded();
        assertEquals("INDETERMINATE",service.validate(der,null,null).result());
        when(authorities.validationPin()).thenReturn("0".repeat(64));
        when(authorities.servingIssuers()).thenReturn(List.of()).thenThrow(new IllegalStateException());
        assertEquals("UNTRUSTED_PATH",service.validate(der,null,null).reason());
        assertEquals("INDETERMINATE",service.validate(der,null,null).result());
    }

    @Test void unknownAlgorithmIsNotAllowed() {
        assertFalse(CertificateValidationService.allowed(mock(X509Certificate.class)));
    }
}
