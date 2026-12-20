package com.pki.ca.service;

import java.net.URI;
import java.security.MessageDigest;
import java.security.cert.*;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

public final class IssuerPolicy {
    private IssuerPolicy() {}

    public static String origin(String value) {
        URI uri=URI.create(value);
        if (!"https".equals(uri.getScheme()) || uri.getHost()==null || uri.getRawUserInfo()!=null
                || uri.getQuery()!=null || uri.getFragment()!=null || !uri.getPath().isEmpty()
                || uri.getPort()==0 || uri.getPort()>65535 || uri.getHost().equalsIgnoreCase("localhost")
                || uri.getHost().startsWith("127.") || uri.getHost().contains(":"))
            throw new IllegalArgumentException("Expected public HTTPS origin without path");
        return value;
    }

    public static void verify(X509Certificate sub,X509Certificate root,String pin) throws Exception {
        if (!pin.matches("(?i)[0-9a-f]{64}") || !MessageDigest.isEqual(HexFormat.of().parseHex(pin),
                MessageDigest.getInstance("SHA-256").digest(root.getEncoded())))
            throw new CertificateException("Trust anchor mismatch");
        root.checkValidity();
        sub.checkValidity();
        root.verify(root.getPublicKey());
        boolean[] usage=sub.getKeyUsage();
        if (root.getBasicConstraints()<1 || root.getKeyUsage()==null || !root.getKeyUsage()[5]
                || !root.getSubjectX500Principal().equals(root.getIssuerX500Principal())
                || sub.getSubjectX500Principal().equals(root.getSubjectX500Principal())
                || sub.getPublicKey().equals(root.getPublicKey()) || sub.getBasicConstraints()!=0
                || usage==null || usage.length<7 || !usage[0] || !usage[5] || !usage[6]
                || !sub.getCriticalExtensionOIDs().containsAll(Set.of("2.5.29.19","2.5.29.15")))
            throw new CertificateException("Invalid issuing CA profile");
        var params=new PKIXParameters(Set.of(new TrustAnchor(root,null)));
        // Provisioning uses the independently authenticated offline root ceremony.
        params.setRevocationEnabled(false);
        CertPathValidator.getInstance("PKIX").validate(
            CertificateFactory.getInstance("X.509").generateCertPath(List.of(sub)),params);
    }
}
