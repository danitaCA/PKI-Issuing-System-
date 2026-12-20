package com.pki.ca.controller;

import com.pki.ca.entity.Certificate;
import com.pki.ca.enums.*;
import com.pki.ca.exception.*;
import com.pki.ca.repository.*;
import com.pki.ca.security.UserPrincipal;
import com.pki.ca.service.*;
import com.pki.ca.dto.request.EnrollmentSubmissionRequest;
import com.pki.ca.dto.response.EnrollmentResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import static com.pki.ca.service.ExpirationService.audit;

@RestController
@RequestMapping("/api/v1/certificates/{serial}")
@Transactional(isolation = Isolation.READ_COMMITTED)
public class LifecycleController {
    private final CertificateRepository certificates;
    private final EnrollmentService enrollment;
    private final EnrollmentRequestRepository requests;
    private final JdbcTemplate db;
    private final Clock clock;

    public LifecycleController(CertificateRepository certificates, EnrollmentService enrollment,
            EnrollmentRequestRepository requests, JdbcTemplate db, Clock clock) {
        this.certificates = certificates;
        this.enrollment = enrollment;
        this.requests = requests;
        this.db = db;
        this.clock = clock;
    }

    private Certificate lock(String serial) {
        return certificates.findLockedBySerialNumber(serial.toLowerCase(Locale.ROOT))
            .orElseThrow(() -> new ResourceNotFoundException("Certificate unavailable"));
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).withNano(0);
    }

    public record Revocation(@NotBlank String reason, @NotBlank @Size(max=1000) String justification) {}
    public record Result(String reason, LocalDateTime revokedAt) {}

    @PostMapping("/revoke")
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER') and !hasRole('AUDITOR')")
    public Result revoke(@PathVariable String serial, @Valid @RequestBody Revocation input,
            @AuthenticationPrincipal UserPrincipal actor, HttpServletRequest http) {
        var cert = lock(serial);
        if (cert.getEnrollmentRequest().getRequester().getId().equals(actor.getId()))
            throw new AccessDeniedException("Independent officer required");
        RevocationReasonCode reason;
        try {
            reason = RevocationReasonCode.valueOf(input.reason());
            if (!reason.isAllowedForLeaf()) throw new IllegalArgumentException();
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid permanent leaf reason","PKI-40051");
        }
        if (cert.getStatus() == CertificateStatus.REVOKED)
            return new Result(cert.getRevocationReason(),cert.getRevokedAt());
        var ca = cert.getCaAuthority();
        String state=db.queryForObject("select status from ca_authorities where id=? for update",String.class,ca.getId());
        if(!"ACTIVE".equals(state) && !"RETIRING".equals(state))
            throw new ConflictException("Issuer unavailable for revocation","PKI-40960");
        LeafIdentity.verify(cert);
        var time = now();
        if (cert.getStatus() != CertificateStatus.ACTIVE || time.isAfter(cert.getNotAfter()))
            throw new ConflictException("Only current active certificates can be revoked","PKI-40951");
        cert.setStatus(CertificateStatus.REVOKED);
        cert.setRevocationReason(reason.name());
        cert.setRevokedAt(time);
        db.update("""
            insert into revocation_records(certificate_id,serial_number,ca_id,reason_code,crl_reason_code,
            revocation_date,initiated_by,comments,client_ip,created_at) values(?,?,?,?,?,?,?,?,?,?)
            """,cert.getId(),cert.getSerialNumber(),ca.getId(),reason.name(),reason.getCrlCode(),
            time,actor.getId(),input.justification(),http.getRemoteAddr(),time);
        audit(db,"CERTIFICATE_REVOKED",actor.getUsername(),"certificate",cert.getSerialNumber(),time);
        return new Result(reason.name(),time);
    }

    @PostMapping("/renew")
    @PreAuthorize("hasRole('END_ENTITY') and !hasRole('AUDITOR')")
    public EnrollmentResponse renew(@PathVariable String serial, @Valid @RequestBody EnrollmentSubmissionRequest input,
            @AuthenticationPrincipal UserPrincipal actor, HttpServletRequest http) {
        var old = lock(serial);
        if (!actor.getId().equals(old.getEnrollmentRequest().getRequester().getId()))
            throw new AccessDeniedException("Owner required");
        LeafIdentity.verify(old);
        if (db.queryForObject("""
            select count(*) from enrollment_requests where renewed_certificate_serial=?
            and status in ('PENDING_REVIEW','PENDING_SECOND_APPROVAL','APPROVED','ISSUED')
            """,Integer.class,old.getSerialNumber()) != 0)
            throw new ConflictException("Renewal already exists","PKI-40952");
        var result = enrollment.submitEnrollmentRequest(input,actor.getId(),http.getRemoteAddr());
        var request = requests.findById(result.getRequestId()).orElseThrow();
        LeafIdentity.checkRenewal(old,request,now());
        if (certificates.existsByPublicKeyFingerprint(request.getPublicKeyFingerprint()))
            throw new BadRequestException("Use a fresh key","PKI-40052");
        request.setRenewedCertificateSerial(old.getSerialNumber());
        audit(db,"RENEWAL_REQUESTED",actor.getUsername(),"certificate",old.getSerialNumber(),now());
        return result;
    }

    @GetMapping("/audit")
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER','AUDITOR')")
    public List<Map<String,Object>> history(@PathVariable String serial) {
        return db.queryForList("""
            select event_type,principal_username,created_at,outcome,details from audit_events
            where resource_type='certificate' and resource_id=? order by id desc limit 100
            """,serial);
    }
}
