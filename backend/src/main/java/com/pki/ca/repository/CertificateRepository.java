package com.pki.ca.repository;

import com.pki.ca.entity.Certificate;
import com.pki.ca.enums.CertificateStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CertificateRepository extends JpaRepository<Certificate, Long>, JpaSpecificationExecutor<Certificate> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<Certificate> findLockedBySerialNumber(String serialNumber);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = """
        insert into audit_events(event_type,principal_username,resource_type,resource_id,outcome,details,created_at)
        values('RENEWAL_ISSUED',?1,'certificate',?2,'SUCCESS',?3,?4)
        """, nativeQuery = true)
    void auditRenewal(String actor, String serial, String successor, java.time.LocalDateTime issued);

    boolean existsByPublicKeyFingerprint(String fingerprint);

    Optional<Certificate> findBySerialNumber(String serialNumber);

    Optional<Certificate> findByEnrollmentRequestId(Long requestId);

    Optional<Certificate> findByFingerprintSha256(String fingerprintSha256);

    boolean existsBySerialNumber(String serialNumber);

    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "enrollmentRequest.profile")
    Page<Certificate> findAll(org.springframework.data.jpa.domain.Specification<Certificate> spec, Pageable pageable);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "enrollmentRequest.profile")
    Page<Certificate> findByEnrollmentRequestRequesterId(Long requesterId, Pageable pageable);

    long countByStatus(CertificateStatus status);
}
