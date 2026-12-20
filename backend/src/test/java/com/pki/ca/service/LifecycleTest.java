package com.pki.ca.service;

import com.pki.ca.entity.*;
import com.pki.ca.enums.*;
import com.pki.ca.exception.BadRequestException;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifecycleTest {
    @Test void permanentReasons() {
        assertEquals(List.of(0,1,3,4,5,9),Arrays.stream(RevocationReasonCode.values())
            .filter(RevocationReasonCode::isAllowedForLeaf).map(RevocationReasonCode::getCrlCode).toList());
    }

    @Test void policyChangesAndKeyReuseBlockRenewal() {
        var profile = new CertificateProfile();
        profile.setActive(true);
        profile.setId(1L);
        var owner = new User();
        owner.setId(1L);
        var original = new EnrollmentRequest();
        var next = new EnrollmentRequest();
        for (var r : List.of(original,next)) {
            r.setProfile(profile);
            r.setRequester(owner);
            r.setSubjectDn("CN=example");
        }
        var cert = new Certificate();
        cert.setEnrollmentRequest(original);
        var now = LocalDateTime.of(2026,1,1,0,0);
        cert.setNotBefore(now.minusDays(1));
        cert.setNotAfter(now.plusDays(1));
        cert.setPublicKeyFingerprint("old");
        next.setPublicKeyFingerprint("old");
        assertThrows(BadRequestException.class,()->LeafIdentity.checkRenewal(cert,next,now));
        next.setPublicKeyFingerprint("fresh");
        LeafIdentity.checkRenewal(cert,next,now);
        profile.setActive(false);
        assertThrows(BadRequestException.class,()->LeafIdentity.checkRenewal(cert,next,now));
    }
}
