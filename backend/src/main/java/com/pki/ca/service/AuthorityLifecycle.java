package com.pki.ca.service;

import com.pki.ca.crypto.*;
import com.pki.ca.dto.request.*;
import com.pki.ca.dto.response.*;
import com.pki.ca.entity.CaAuthority;
import com.pki.ca.enums.CaStatus;
import com.pki.ca.exception.*;
import com.pki.ca.security.UserPrincipal;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED,rollbackFor=Exception.class)
public class AuthorityLifecycle {
    private final JdbcTemplate db;
    private final CaAuthorityService authorities;
    private final CryptoProvider crypto;
    private final Clock clock;
    @org.springframework.beans.factory.annotation.Autowired
    private StatusService publication;
    @Value("${app.ca.algorithms:RSA-3072,RSA-4096}")
    private List<String> policy;
    @Value("${app.hsm.slot-list-index:1}")
    private int slot;
    @Value("${app.ca.trusted-root-sha256:}")
    private String root;
    @Value("${app.ca.warning-days:90}")
    private int warning;

    public AuthorityLifecycle(JdbcTemplate db,CaAuthorityService authorities,CryptoProvider crypto,Clock clock) {
        this.db=db;
        this.authorities=authorities;
        this.crypto=crypto;
        this.clock=clock;
    }

    private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC); }

    private void serialize() {
        require(db.queryForObject("select restricted from ca_control where id=1 for update",Integer.class)==0);
    }

    private static void require(boolean condition) {
        if (!condition) throw new ConflictException("CA lifecycle precondition failed","PKI-40960");
    }

    private void audit(String event,UserPrincipal actor,long id) {
        ExpirationService.audit(db,event,actor.getUsername(),"authority",Long.toString(id),now());
    }

    private String state(long id) {
        var states=db.queryForList("select status from ca_authorities where id=? for update",String.class,id);
        if(states.isEmpty()) throw new ResourceNotFoundException("Unknown authority");
        return states.getFirst();
    }

    private Long predecessor() {
        var ids=db.queryForList("""
            select id from ca_authorities where status='ACTIVE' or
              (status='COMPROMISED' and activated_at is not null and retiring_at is null)
            order by case when status='ACTIVE' then 0 else 1 end,id desc limit 1
            """,Long.class);
        return ids.isEmpty()?null:ids.getFirst();
    }

    @PreAuthorize("hasRole('CA_ADMIN') and !hasRole('AUDITOR')")
    public CaInitResponse begin(CaInitRequest input,UserPrincipal actor) throws Exception {
        serialize();
        require(crypto instanceof Pkcs11HsmAdapter && crypto.isHsmAvailable());
        require(warning>0 && authorities.cryptoperiodDays()>0 && root.matches("(?i)[a-f0-9]{64}") && policy.contains(input.getAlgorithm())
                && Set.of("RSA-3072","RSA-4096").contains(input.getAlgorithm()));
        require(input.getCaName().length()<=64 && input.getSubjectDn().length()<=255);
        require(db.queryForObject("select count(*) from ca_authorities where status in ('INITIALIZING','PENDING_ROOT_SIGNATURE','PENDING_ACTIVATION')",Integer.class)==0);
        new org.bouncycastle.asn1.x500.X500Name(input.getSubjectDn());
        var old=predecessor();
        String alias="issuer-"+UUID.randomUUID();
        input.setHsmKeyAlias(alias);
        input.setHsmSlotId(Integer.toString(slot));
        var init=authorities.initCaKey(input);
        ((Pkcs11HsmAdapter)crypto).bindPending(alias);
        db.update("""
            update ca_authorities set status='PENDING_ROOT_SIGNATURE',predecessor_id=?,requested_by=?,csr_pem=?
            where id=?
            """,old,actor.getId(),init.getCaCsrPem(),init.getCaId());
        for (String event:List.of("ROLLOVER_REQUESTED","CA_KEY_GENERATED","CA_CSR_CREATED")) audit(event,actor,init.getCaId());
        init.setStatus("PENDING_ROOT_SIGNATURE");
        return init;
    }

    public static String fingerprint(String pem) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(LeafIdentity.parse(pem).getEncoded()));
    }

    @PreAuthorize("hasRole('CA_ADMIN') and !hasRole('AUDITOR')")
    public CaResponse stage(CaImportCertRequest input,UserPrincipal actor) throws Exception {
        serialize();
        long id=input.getCaId();
        require(state(id).equals("PENDING_ROOT_SIGNATURE"));
        var ca=authorities.byId(id);
        require(policy.contains(ca.getAlgorithm()));
        require(input.getCertificatePem().trim().matches("-----BEGIN CERTIFICATE-----[A-Za-z0-9+/=\\s]+-----END CERTIFICATE-----")
                && input.getRootCertificatePem().trim().matches("-----BEGIN CERTIFICATE-----[A-Za-z0-9+/=\\s]+-----END CERTIFICATE-----"));
        var cert=LeafIdentity.parse(input.getCertificatePem());
        require(cert.getPublicKey() instanceof java.security.interfaces.RSAPublicKey rsa
                && ca.getAlgorithm().equals("RSA-"+rsa.getModulus().bitLength())
                && Set.of("1.2.840.113549.1.1.11","1.2.840.113549.1.1.12","1.2.840.113549.1.1.13",
                    "1.2.840.10045.4.3.2","1.2.840.10045.4.3.3","1.2.840.10045.4.3.4").contains(cert.getSigAlgOID()));
        var result=authorities.stage(input);
        db.update("update ca_authorities set imported_by=?,certificate_sha256=? where id=?",
                actor.getId(),fingerprint(input.getCertificatePem()),id);
        audit("CA_CERTIFICATE_IMPORTED",actor,id);
        return result;
    }

    @PreAuthorize("hasRole('SECURITY_OFFICER') and !hasRole('AUDITOR')")
    public void activate(long id,String expected,UserPrincipal actor) throws Exception {
        serialize();
        require(state(id).equals("PENDING_ACTIVATION"));
        var row=db.queryForMap("select requested_by,imported_by,predecessor_id,certificate_sha256 from ca_authorities where id=?",id);
        if(actor.getId().equals(row.get("requested_by")) || actor.getId().equals(row.get("imported_by")))
            throw new AccessDeniedException("Independent officer required");
        Long old=predecessor();
        require(Objects.equals(old,row.get("predecessor_id")));
        var ca=authorities.byId(id);
        require(Objects.equals(expected,row.get("certificate_sha256")) && expected.equals(fingerprint(ca.getCertificatePem()))
                && policy.contains(ca.getAlgorithm()) && now().isBefore(ca.getCreatedAt().plusDays(authorities.cryptoperiodDays())));
        var chain=java.security.cert.CertificateFactory.getInstance("X.509").generateCertificates(
                new java.io.ByteArrayInputStream(ca.getChainPem().getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        require(chain.size()==2);
        IssuerPolicy.verify(LeafIdentity.parse(ca.getCertificatePem()),
                (java.security.cert.X509Certificate)new ArrayList<>(chain).getLast(),root);
        require(keyMatches(ca));
        var challenge=new byte[32];
        new java.security.SecureRandom().nextBytes(challenge);
        var signer=crypto.createContentSigner(ca.getHsmKeyAlias(),"SHA256withRSA");
        signer.getOutputStream().write(challenge);
        var verifier=java.security.Signature.getInstance("SHA256withRSA");
        verifier.initVerify(LeafIdentity.parse(ca.getCertificatePem()));
        verifier.update(challenge);
        require(verifier.verify(signer.getSignature()));
        if(old!=null && state(old).equals("ACTIVE")) {
            db.update("update ca_authorities set status='RETIRING',retiring_at=?,version=version+1 where id=?",now(),old);
            audit("CA_RETIRING",actor,old);
        }
        db.update("update ca_authorities set approved_by=?,activated_at=?,status='ACTIVE',version=version+1 where id=?",actor.getId(),now(),id);
        db.update("update ca_control set legacy_id=coalesce(legacy_id,?) where id=1",id);
        audit("ROLLOVER_APPROVED",actor,id);
        audit("CA_ACTIVATED",actor,id);
    }

    @PreAuthorize("hasRole('SECURITY_OFFICER') and !hasRole('AUDITOR')")
    public void compromise(long id,String reason,UserPrincipal actor) {
        serialize();
        require(Set.of("ACTIVE","RETIRING","SUSPENDED","PENDING_ACTIVATION","RETIRED").contains(state(id)));
        require(!reason.isBlank() && reason.length()<=500);
        if(state(id).equals("ACTIVE")) {
            db.update("update ca_control set request_cutoff=(select coalesce(max(id),0) from enrollment_requests) where id=1");
            db.update("update ca_authorities set activated_at=coalesce(activated_at,created_at) where id=?",id);
        }
        db.update("insert into ca_incidents(ca_id,declared_by,declared_at,reason) values(?,?,?,?)",id,actor.getId(),now(),reason);
        db.update("update ca_authorities set status='COMPROMISED',version=version+1 where id=?",id);
        audit("CA_COMPROMISED",actor,id);
    }

    @PreAuthorize("hasRole('SECURITY_OFFICER') and !hasRole('AUDITOR')")
    public void retire(long id,UserPrincipal actor) {
        serialize();
        require(state(id).equals("RETIRING"));
        require(db.queryForObject("select count(*) from certificates where ca_id=? and not_after>=?",Integer.class,id,now())==0);
        require(db.queryForObject("select count(*) from crl_records where ca_id=? and next_update>?",Integer.class,id,now())==0);
        db.update("update ca_authorities set status='RETIRED',retired_at=?,version=version+1 where id=?",now(),id);
        audit("CA_RETIRED",actor,id);
    }

    @PreAuthorize("hasRole('CA_ADMIN') and !hasRole('AUDITOR')")
    public void abandon(long id,UserPrincipal actor) {
        serialize();
        require(Set.of("INITIALIZING","PENDING_ROOT_SIGNATURE","PENDING_ACTIVATION").contains(state(id)));
        db.update("update ca_authorities set status='DECOMMISSIONED',version=version+1 where id=?",id);
        audit("ROLLOVER_ABANDONED",actor,id);
    }

    private boolean keyMatches(CaAuthority ca) {
        try {
            if(!crypto.isHsmAvailable() || !crypto.keyExists(ca.getHsmKeyAlias())) return false;
            var pub=crypto.getPublicKey(ca.getHsmKeyAlias());
            if(!pub.equals(LeafIdentity.parse(ca.getCertificatePem()).getPublicKey())) return false;
            if(crypto instanceof Pkcs11HsmAdapter && crypto.getPrivateKey(ca.getHsmKeyAlias()).getEncoded()!=null) return false;
            db.update("update ca_authorities set last_key_check=? where id=?",now(),ca.getId());
            return true;
        } catch(Exception e) { return false; }
    }

    @Transactional(propagation=Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER','AUDITOR')")
    public List<Map<String,Object>> inventory() throws Exception {
        var rows=db.queryForList("""
            select id,ca_name,subject_dn,issuer_dn,algorithm,hsm_slot_id,hsm_key_alias,created_at,activated_at,
            predecessor_id,retiring_at,retired_at,not_after,status,certificate_sha256,last_key_check,
            (select declared_at from ca_incidents i where i.ca_id=a.id) as declared_at,
            (select reason from ca_incidents i where i.ca_id=a.id) as reason,
            (select count(*) from certificates c where c.ca_id=a.id) as leaf_count,
            (select max(crl_number) from crl_records r where r.ca_id=a.id) as crl_number,
            (select max(next_update) from crl_records r where r.ca_id=a.id) as next_update
            from ca_authorities a order by id
            """);
        for(var row:rows) {
            long id=((Number)row.get("id")).longValue();
            var ca=authorities.byId(id);
            boolean hasCert=ca.getCertificatePem().contains("BEGIN CERTIFICATE");
            if(hasCert) row.put("certificate_sha256",fingerprint(ca.getCertificatePem()));
            var deadline=ca.getCreatedAt().plusDays(authorities.cryptoperiodDays());
            row.put("key_deadline",deadline);
            row.put("warning",deadline.isBefore(now().plusDays(warning)) || hasCert && ca.getNotAfter().isBefore(now().plusDays(warning)));
            boolean available=hasCert && ca.getStatus()!=CaStatus.COMPROMISED && keyMatches(ca);
            row.put("key_available",available);
            boolean current=false;
            try { publication.current(id); current=true; }
            catch(RuntimeException unavailable) { /* Report unavailable, never fall back to another issuer. */ }
            row.put("crl_current",current);
            row.put("ocsp_eligible",available && ca.getStatus().servesStatus() && now().isBefore(ca.getNotAfter()));
            row.put("protection",available && crypto instanceof Pkcs11HsmAdapter ? "PKCS11_NON_EXPORTABLE" : "UNVERIFIED");
        }
        return rows;
    }
}
