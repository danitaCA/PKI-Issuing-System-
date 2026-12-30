package com.pki.ca.service;

import java.io.ByteArrayInputStream;
import java.security.cert.*;
import java.security.interfaces.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class CertificateValidationService {
    private final JdbcTemplate db;
    private final CaAuthorityService authorities;
    private static final String BEGIN="-----BEGIN CERTIFICATE-----", END="-----END CERTIFICATE-----";
    private static final Pattern DNS=Pattern.compile("(?i)[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)*");
    private static final Map<String,String> PURPOSES=Map.of(
        "TLS_SERVER","1.3.6.1.5.5.7.3.1","TLS_CLIENT","1.3.6.1.5.5.7.3.2",
        "CODE_SIGNING","1.3.6.1.5.5.7.3.3","EMAIL","1.3.6.1.5.5.7.3.4");

    public CertificateValidationService(JdbcTemplate db,CaAuthorityService authorities) {
        this.db=db;
        this.authorities=authorities;
    }

    public record Result(boolean valid,String status,String result,String reason,boolean chainValidated,
                         String expirationStatus,String revocationStatus,String notBefore,String notAfter) {}
    public static Result failure(String reason) {
        return new Result(false,"INVALID","INVALID",reason,false,"UNKNOWN","UNKNOWN",null,null);
    }
    private static Result unknown(String reason) {
        return new Result(false,"INDETERMINATE","INDETERMINATE",reason,false,"UNKNOWN","UNKNOWN",null,null);
    }

    public static byte[] decodePem(String pem) {
        if(pem==null || pem.length()>24000) throw new IllegalArgumentException();
        String s=pem.strip();
        if(!s.startsWith(BEGIN) || !s.endsWith(END)) throw new IllegalArgumentException();
        return Base64.getDecoder().decode(s.substring(BEGIN.length(),s.length()-END.length())
            .replace("\n","").replace("\r",""));
    }

    static boolean allowed(X509Certificate c) {
        boolean key=c.getPublicKey() instanceof RSAPublicKey r && r.getModulus().bitLength()>=2048
            || c.getPublicKey() instanceof ECPublicKey e && e.getParams().getOrder().bitLength()>=256;
        return key && Set.of("1.2.840.113549.1.1.11","1.2.840.113549.1.1.12","1.2.840.113549.1.1.13",
            "1.2.840.10045.4.3.2","1.2.840.10045.4.3.3","1.2.840.10045.4.3.4").contains(c.getSigAlgOID());
    }

    static String policy(X509Certificate leaf,String purpose,String dns) throws CertificateException {
        if(!allowed(leaf)) return "ALGORITHM_POLICY";
        boolean[] ku=leaf.getKeyUsage();
        if(leaf.getBasicConstraints()!=-1 || ku==null || ku.length<7 || !ku[0] || ku[5] || ku[6])
            return "KEY_USAGE";
        var eku=leaf.getExtendedKeyUsage();
        if(!PURPOSES.containsKey(purpose) || eku==null || !eku.contains(PURPOSES.get(purpose))) return "EXTENDED_KEY_USAGE";
        if(dns!=null) {
            if(!purpose.equals("TLS_SERVER") || dns.length()>253 || !DNS.matcher(dns).matches()) return "BAD_IDENTITY";
            var names=leaf.getSubjectAlternativeNames();
            if(names==null || names.stream().noneMatch(n->Integer.valueOf(2).equals(n.get(0))
                && n.get(1) instanceof String name && dns.equalsIgnoreCase(name))) return "IDENTITY_MISMATCH";
        }
        return null;
    }

    public Result validate(byte[] der,String purpose,String dns) {
        if(der==null || der.length==0 || der.length>16384) return failure("SIZE");
        X509Certificate leaf;
        try {
            leaf=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
            if(!Arrays.equals(der,leaf.getEncoded())) return failure("MALFORMED");
            leaf.checkValidity();
            String problem=policy(leaf,purpose==null?"TLS_SERVER":purpose,dns);
            if(problem!=null) return failure(problem);
        } catch(CertificateExpiredException ex) { return failure("EXPIRED"); }
        catch(CertificateNotYetValidException ex) { return failure("NOT_YET_VALID"); }
        catch(Exception ex) { return failure("MALFORMED"); }

        try {
            String pin=authorities.validationPin();
            if(pin==null || pin.isBlank()) return unknown("NO_TRUST_ANCHOR");
            var factory=CertificateFactory.getInstance("X.509");
            for(var ca:authorities.servingIssuers()) {
                var issuer=LeafIdentity.parse(ca.getCertificatePem());
                if(!issuer.getSubjectX500Principal().equals(leaf.getIssuerX500Principal())) continue;
                var chain=new ArrayList<>(factory.generateCertificates(new ByteArrayInputStream(
                    ca.getChainPem().getBytes(java.nio.charset.StandardCharsets.US_ASCII))));
                if(chain.size()!=2 || !issuer.equals(chain.getFirst())) return unknown("ISSUER_CONFIGURATION");
                var root=(X509Certificate)chain.getLast();
                if(!allowed(root) || !allowed(issuer)) continue;
                try {
                    IssuerPolicy.verify(issuer,root,pin);
                    var params=new PKIXParameters(Set.of(new TrustAnchor(root,null)));
                    // Fixed local path only. The authoritative status query below is mandatory.
                    params.setRevocationEnabled(false);
                    CertPathValidator.getInstance("PKIX").validate(factory.generateCertPath(List.of(leaf,issuer)),params);
                } catch(java.security.GeneralSecurityException invalid) { continue; }
                return localStatus(ca.getId(),ca.getCertificatePem(),leaf);
            }
            return failure("UNTRUSTED_PATH");
        } catch(Exception unavailable) { return unknown("STATUS_UNAVAILABLE"); }
    }

    private Result localStatus(long id,String pem,X509Certificate leaf) {
        return db.query("""
            select c.certificate_pem,c.status,c.revoked_at,r.certificate_id,a.certificate_pem
              from certificates c join ca_authorities a on a.id=c.ca_id
              left join revocation_records r on r.certificate_id=c.id
             where a.id=? and a.status in ('ACTIVE','RETIRING') and c.serial_number=?
            """,rs->{
                if(!rs.next() || !pem.equals(rs.getString(5))) return unknown("STATUS_UNAVAILABLE");
                try {
                    if(!leaf.equals(LeafIdentity.parse(rs.getString(1)))) return failure("CERTIFICATE_MISMATCH");
                } catch(Exception ex) { return unknown("STATUS_UNAVAILABLE"); }
                boolean revoked=rs.getObject(3)!=null || rs.getObject(4)!=null || "REVOKED".equals(rs.getString(2));
                if(!revoked && !"ACTIVE".equals(rs.getString(2))) return unknown("STATUS_UNAVAILABLE");
                if(rs.next()) return unknown("AMBIGUOUS_STATUS");
                return new Result(!revoked,revoked?"REVOKED":"GOOD",revoked?"INVALID":"VALID",revoked?"REVOKED":"OK",
                    true,"ACTIVE",revoked?"REVOKED":"NOT_REVOKED",leaf.getNotBefore().toInstant().toString(),
                    leaf.getNotAfter().toInstant().toString());
            },id,String.format(Locale.ROOT,"%032x",leaf.getSerialNumber()));
    }
}
