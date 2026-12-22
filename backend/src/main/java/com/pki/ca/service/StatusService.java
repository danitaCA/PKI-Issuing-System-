package com.pki.ca.service;

import com.pki.ca.ops.WorkTimings;

import com.pki.ca.crypto.CryptoProvider;
import com.pki.ca.entity.CaAuthority;
import java.math.BigInteger;
import org.bouncycastle.cert.ocsp.*;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import java.security.cert.X509Certificate;
import java.time.*;
import java.util.*;
import org.bouncycastle.asn1.x509.*;
import org.bouncycastle.cert.jcajce.*;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class StatusService {
    private final JdbcTemplate db;
    private final CaAuthorityService authorities;
    private final CryptoProvider crypto;
    private final CertificateBuilderService builder;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Value("${app.crl.lifetime-seconds:0}")
    private long lifetime;
    @org.springframework.beans.factory.annotation.Value("${app.crl.backdate-seconds:0}")
    private long backdate;
    @org.springframework.beans.factory.annotation.Value("${app.crl.refresh-seconds:600}")
    private long refresh = 600;

    public StatusService(JdbcTemplate db, CaAuthorityService authorities, CryptoProvider crypto,
            CertificateBuilderService builder, Clock clock) {
        this.db = db;
        this.authorities = authorities;
        this.crypto = crypto;
        this.builder = builder;
        this.clock = clock;
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC).withNano(0);
    }

    private static Date date(LocalDateTime t) { return Date.from(t.toInstant(ZoneOffset.UTC)); }

    private X509Certificate issuer(CaAuthority ca, int usage, LocalDateTime until) throws Exception {
        return validateIssuer(LeafIdentity.parse(ca.getCertificatePem()),usage,until);
    }

    private X509Certificate validateIssuer(X509Certificate cert, int usage, LocalDateTime until) throws Exception {
        cert.checkValidity(date(now()));
        cert.checkValidity(date(until));
        boolean[] flags = cert.getKeyUsage();
        if (cert.getBasicConstraints()!=0 || flags==null || flags.length<=usage || !flags[usage]
                || cert.getIssuerX500Principal().equals(cert.getSubjectX500Principal()))
            throw new IllegalStateException("Unauthorized issuer");
        return cert;
    }

    private void lock(CaAuthority ca) {
        db.queryForObject("select id from ca_authorities where id=? and status in ('ACTIVE','RETIRING') for update",
            Long.class,ca.getId());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED,rollbackFor=Exception.class)
    public long generate(String actor) throws Exception {
        return publish(actor,false,authorities.getActiveCa());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED,rollbackFor=Exception.class)
    public long publishIfDue() throws Exception {
        return publish("scheduler",true,authorities.getActiveCa());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED,rollbackFor=Exception.class)
    public long refreshIssuer(long id) throws Exception {
        return publish("scheduler",true,authorities.byId(id));
    }

    private long publish(String actor, boolean automatic,CaAuthority ca) throws Exception {
        lock(ca);
        var time = now();
        if (ca.getStatus()==com.pki.ca.enums.CaStatus.RETIRING &&
            db.queryForObject("select count(*) from certificates where ca_id=? and not_after>=?",Integer.class,ca.getId(),time)==0) return 0;
        long seconds = lifetime == 0 ? ca.getCrlValidityHours()*3600L : lifetime;
        if (backdate<0 || backdate>300 || refresh<1 || seconds<=refresh)
            throw new IllegalStateException("Invalid CRL timing policy");
        var next = time.plusSeconds(seconds);
        var last = db.queryForObject("select coalesce(max(crl_number),0) from crl_records where ca_id=?",
            Long.class,ca.getId());
        var sequence = db.queryForList("select last_crl_number from crl_sequences where ca_id=? for update",
            Long.class,ca.getId());
        if (sequence.isEmpty()) {
            if (last!=0) throw new IllegalStateException("Missing publication sequence");
            db.update("insert into crl_sequences(ca_id,last_crl_number,updated_at) values(?,?,?)",ca.getId(),last,time);
        } else if (!sequence.getFirst().equals(last)) {
            throw new IllegalStateException("CRL sequence requires reconciliation");
        }
        if (automatic && last>0 && db.queryForObject("""
            select count(*) from crl_records where ca_id=? and crl_number=? and this_update<=?
            and next_update>? and revoked_entries_count=(select count(*) from revocation_records where ca_id=?)
            """,Integer.class,ca.getId(),last,time,time.plusSeconds(refresh),ca.getId())==1) return 0;
        if (db.queryForObject("select count(*) from crl_records where ca_id=? and this_update>?",
                Integer.class,ca.getId(),time)>0) throw new IllegalStateException("Clock rollback");
        if (!next.isAfter(time)) throw new IllegalStateException("Invalid CRL lifetime");
        var cert = issuer(ca,6,next);
        var number = Math.incrementExact(last);
        var issued = time.minusSeconds(backdate);
        var latestEvent = db.queryForObject("select max(revocation_date) from revocation_records where ca_id=?",
            LocalDateTime.class,ca.getId());
        if (latestEvent!=null && latestEvent.isAfter(issued)) issued=latestEvent;
        var crl = new JcaX509v2CRLBuilder(cert,date(issued));
        crl.setNextUpdate(date(next));
        crl.addExtension(Extension.cRLNumber,false,new CRLNumber(BigInteger.valueOf(number)));
        crl.addExtension(Extension.authorityKeyIdentifier,false,
            new JcaX509ExtensionUtils().createAuthorityKeyIdentifier(cert));
        long crlLap=WorkTimings.start();
        int count = db.query("""
            select serial_number,revocation_date,crl_reason_code from revocation_records
            where ca_id=? order by id
            """,rs -> {
                int total=0;
                while (rs.next()) {
                    var revoked = rs.getObject(2,LocalDateTime.class);
                    if (revoked.isAfter(time)) throw new IllegalStateException("Future revocation");
                    crl.addCRLEntry(new BigInteger(rs.getString(1),16),date(revoked),rs.getInt(3));
                    total++;
                }
                return total;
            },ca.getId());
        var algorithm = builder.resolveSignatureAlgorithm(ca.getAlgorithm());
        crlLap=WorkTimings.end("crl.rows",crlLap);
        var signed = crl.build(crypto.createContentSigner(ca.getHsmKeyAlias(),algorithm));
        crlLap=WorkTimings.end("crl.sign",crlLap);
        if (!signed.isSignatureValid(new JcaContentVerifierProviderBuilder().build(cert.getPublicKey()))
                || !now().isBefore(next)) throw new IllegalStateException("Invalid CRL");
        ExpirationService.audit(db,"CRL_GENERATED",actor,"crl",ca.getId()+"/"+number,time);
        db.update("update crl_sequences set last_crl_number=?,updated_at=? where ca_id=?",number,time,ca.getId());
        db.update("""
            insert into crl_records(ca_id,crl_number,this_update,next_update,revoked_entries_count,
            crl_der_bytes,crl_pem,signature_algorithm,generated_by,created_at) values(?,?,?,?,?,?,?,?,?,?)
            """,ca.getId(),number,issued,next,count,signed.getEncoded(),builder.convertToPem(signed),algorithm,actor,time);
        ExpirationService.audit(db,"CRL_PUBLISHED",actor,"crl",ca.getId()+"/"+number,time);
        WorkTimings.end("crl.publish",crlLap);
        return number;
    }

    @Transactional(readOnly=true)
    public byte[] current() { return currentFor(authorities.legacy()); }

    @Transactional(readOnly=true)
    public byte[] current(long id) { return currentFor(authorities.byId(id)); }

    private byte[] currentFor(CaAuthority ca) {
        if(db.queryForObject("select count(*) from ca_authorities where id=? and status in ('ACTIVE','RETIRING')",Integer.class,ca.getId())!=1)
            throw new IllegalStateException("Unavailable issuer");
        var time = now();
        record Artifact(long number,byte[] der) {}
        var artifacts = db.query("""
            select crl_number,crl_der_bytes from crl_records where ca_id=? and this_update<=? and next_update>?
            and crl_number=(select last_crl_number from crl_sequences where ca_id=?)
            and crl_number=(select max(crl_number) from crl_records where ca_id=?)
            and revoked_entries_count=(select count(*) from revocation_records where ca_id=?)
            """,(rs,row)->new Artifact(rs.getLong(1),rs.getBytes(2)),ca.getId(),time,time,ca.getId(),ca.getId(),ca.getId());
        if (artifacts.isEmpty()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        try {
            var signed = new org.bouncycastle.cert.X509CRLHolder(artifacts.getFirst().der());
            var signer = issuer(ca,6,time);
            var number = CRLNumber.getInstance(signed.getExtension(Extension.cRLNumber).getParsedValue()).getCRLNumber();
            if (!number.equals(BigInteger.valueOf(artifacts.getFirst().number())) || !signed.getIssuer().equals(new JcaX509CertificateHolder(signer).getSubject())
                    || signed.getThisUpdate().after(date(time)) || !signed.getNextUpdate().after(date(time))
                    || !signed.isSignatureValid(new JcaContentVerifierProviderBuilder().build(signer.getPublicKey())))
                throw new IllegalStateException("Invalid published CRL");
            return artifacts.getFirst().der();
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    public boolean available() {
        var ca = authorities.getActiveCa();
        return crypto.isHsmAvailable() && crypto.keyExists(ca.getHsmKeyAlias());
    }

    public static byte[] error(int status) throws Exception {
        return new OCSPRespBuilder().build(status,null).getEncoded();
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public byte[] respond(byte[] body) throws Exception {
        long lap = WorkTimings.start();
        CertificateID id;
        try {
            if (body.length>16384) throw new IllegalArgumentException();
            var req = new OCSPReq(body);
            var requests = req.getRequestList();
            if (req.getVersionNumber()!=1 || req.isSigned() || req.getRequestorName()!=null
                    || req.hasExtensions() || requests.length!=1
                    || requests[0].getSingleRequestExtensions()!=null
                    || !Arrays.equals(req.getEncoded(),body)) throw new IllegalArgumentException();
            id = requests[0].getCertID();
            if (!Set.of("1.3.14.3.2.26","2.16.840.1.101.3.4.2.1").contains(id.getHashAlgOID().getId())
                    || id.getSerialNumber().signum()<=0 || id.getSerialNumber().bitLength()>159)
                throw new IllegalArgumentException();
            int length = id.getHashAlgOID().getId().startsWith("1.") ? 20 : 32;
            if (id.getIssuerNameHash().length!=length || id.getIssuerKeyHash().length!=length)
                throw new IllegalArgumentException();
        } catch (Exception invalid) {
            return error(OCSPRespBuilder.MALFORMED_REQUEST);
        }
        lap = WorkTimings.end("ocsp.parse",lap);
        CaAuthority match=null;
        X509Certificate parsed=null;
        JcaX509CertificateHolder holder=null;
        var digests=new JcaDigestCalculatorProviderBuilder().build();
        for(var candidate:authorities.servingIssuers()) {
            var certificate=LeafIdentity.parse(candidate.getCertificatePem());
            var candidateHolder=new JcaX509CertificateHolder(certificate);
            if(id.matchesIssuer(candidateHolder,digests)) {
                parsed=certificate;
                holder=candidateHolder;
                if(match!=null) return error(OCSPRespBuilder.UNAUTHORIZED);
                match=candidate;
            }
        }
        if(match==null) return error(OCSPRespBuilder.UNAUTHORIZED);
        lap = WorkTimings.end("ocsp.match",lap);
        final var ca=match;
        lock(ca);
        var time = now();
        lap = WorkTimings.end("ocsp.lock",lap);
        var next = time.plusMinutes(5);
        var cert = validateIssuer(parsed,0,next);
        if (!id.matchesIssuer(holder,digests))
            return error(OCSPRespBuilder.UNAUTHORIZED);
        lap = WorkTimings.end("ocsp.issuer",lap);
        var serial = String.format(Locale.ROOT,"%032x",id.getSerialNumber());
        CertificateStatus status = db.query("""
            select c.status,r.revocation_date,r.crl_reason_code,c.certificate_pem,c.revoked_at
            from certificates c left join revocation_records r on r.certificate_id=c.id
            where c.ca_id=? and c.serial_number=?
            """,rs -> {
                if (!rs.next()) return new UnknownStatus();
                var revoked = rs.getObject(2,LocalDateTime.class);
                if (revoked!=null) {
                    if (revoked.isAfter(time)) throw new IllegalStateException();
                    return new RevokedStatus(date(revoked),rs.getInt(3));
                }
                if (rs.getObject(5)!=null || !Set.of("ACTIVE","EXPIRED").contains(rs.getString(1)))
                    throw new IllegalStateException("Inconsistent revocation status");
                try {
                    var leaf = LeafIdentity.parse(rs.getString(4));
                    leaf.verify(cert.getPublicKey());
                    if (!leaf.getSerialNumber().equals(id.getSerialNumber()) || leaf.getBasicConstraints()!=-1
                            || !leaf.getIssuerX500Principal().equals(cert.getSubjectX500Principal()))
                        throw new IllegalStateException();
                } catch (Exception invalid) {
                    throw new IllegalStateException("Certificate binding failed");
                }
                return CertificateStatus.GOOD;
            },ca.getId(),serial);
        lap = WorkTimings.end("ocsp.status",lap);
        var response = new BasicOCSPRespBuilder(new RespID(holder.getSubject()));
        response.addResponse(id,status,date(time),date(next),null);
        var signed = response.build(crypto.createContentSigner(ca.getHsmKeyAlias(),
            builder.resolveSignatureAlgorithm(ca.getAlgorithm())),null,date(time));
        lap = WorkTimings.end("ocsp.sign",lap);
        if (!signed.isSignatureValid(new JcaContentVerifierProviderBuilder().build(cert.getPublicKey()))
                || now().isBefore(time) || !now().isBefore(next)) return error(OCSPRespBuilder.TRY_LATER);
        lap = WorkTimings.end("ocsp.verify",lap);
        return new OCSPRespBuilder().build(OCSPRespBuilder.SUCCESSFUL,signed).getEncoded();
    }

    public List<Map<String,Object>> history() {
        return db.queryForList("""
            select crl_number,this_update,next_update,revoked_entries_count from crl_records
            where ca_id=? order by crl_number desc limit 100
            """,authorities.getActiveCa().getId());
    }
}
