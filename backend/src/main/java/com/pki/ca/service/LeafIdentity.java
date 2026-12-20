package com.pki.ca.service;

import com.pki.ca.entity.Certificate;
import com.pki.ca.entity.EnrollmentRequest;
import com.pki.ca.enums.CertificateStatus;
import com.pki.ca.exception.BadRequestException;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.LocalDateTime;
import java.util.Objects;

public final class LeafIdentity {
    private LeafIdentity() {}

    public static X509Certificate parse(String pem) throws Exception {
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(
            new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII)));
    }

    public static void verify(Certificate cert) {
        try {
            var leaf = parse(cert.getCertificatePem());
            var issuer = parse(cert.getCaAuthority().getCertificatePem());
            leaf.verify(issuer.getPublicKey());
            if (issuer.getBasicConstraints() >= 0 && leaf.getBasicConstraints() == -1
                    && leaf.getIssuerX500Principal().equals(issuer.getSubjectX500Principal())
                    && leaf.getSerialNumber().equals(new BigInteger(cert.getSerialNumber(),16))) return;
        } catch (Exception ignored) {
            // Invalid issuer or certificate data must block the operation.
        }
        throw new BadRequestException("Unverified end entity certificate","PKI-40053");
    }

    public static void checkRenewal(Certificate old, EnrollmentRequest next, LocalDateTime now) {
        var prior = old.getEnrollmentRequest();
        if (old.getStatus() != CertificateStatus.ACTIVE || old.getRenewedToSerial() != null
                || now.isBefore(old.getNotBefore()) || now.isAfter(old.getNotAfter())
                || !prior.getRequester().getId().equals(next.getRequester().getId())
                || !prior.getProfile().getId().equals(next.getProfile().getId())
                || !next.getProfile().isActive()
                || !prior.getSubjectDn().equals(next.getSubjectDn())
                || !Objects.equals(prior.getSanEntries(),next.getSanEntries())
                || old.getPublicKeyFingerprint().equals(next.getPublicKeyFingerprint()))
            throw new BadRequestException("Renewal requires current certificate, same identity and profile, and fresh key","PKI-40054");
    }
}
