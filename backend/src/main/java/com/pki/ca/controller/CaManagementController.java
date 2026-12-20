package com.pki.ca.controller;

import com.pki.ca.dto.request.CaImportCertRequest;
import com.pki.ca.dto.request.CaInitRequest;
import com.pki.ca.dto.response.CaInitResponse;
import com.pki.ca.dto.response.CaResponse;
import com.pki.ca.service.CaAuthorityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/ca")
@Tag(name = "CA Management", description = "Endpoints for managing the Issuing Certificate Authority, HSM initialization, and certificate downloads")
public class CaManagementController {

    private final CaAuthorityService caAuthorityService;

    private final com.pki.ca.service.AuthorityLifecycle lifecycle;

    public CaManagementController(CaAuthorityService caAuthorityService,com.pki.ca.service.AuthorityLifecycle lifecycle) {
        this.lifecycle=lifecycle;
        this.caAuthorityService = caAuthorityService;
    }

    @GetMapping
    @Operation(summary = "Get CA operational status and metadata")
    public ResponseEntity<CaResponse> getCaMetadata() {
        return ResponseEntity.ok(caAuthorityService.getCaMetadata());
    }

    @GetMapping(value="/issuer.der",produces="application/pkix-cert")
    public byte[] issuerDer() throws Exception {
        var pem=caAuthorityService.legacy().getCertificatePem();
        return java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(
            new java.io.ByteArrayInputStream(pem.getBytes(java.nio.charset.StandardCharsets.US_ASCII))).getEncoded();
    }

    @GetMapping(value = "/certificate", produces = "application/x-pem-file")
    @Operation(summary = "Download public X.509 certificate of the Issuing CA")
    public ResponseEntity<byte[]> downloadCaCertificate() {
        String certPem = caAuthorityService.getCaCertificatePem();
        byte[] bytes = certPem.getBytes(StandardCharsets.UTF_8);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/x-pem-file"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"issuing-ca.crt\"")
                .body(bytes);
    }

    @GetMapping(value = "/chain", produces = "application/x-pem-file")
    @Operation(summary = "Download complete PEM bundle containing Issuing CA + Root CA")
    public ResponseEntity<byte[]> downloadCaChain() {
        String chainPem = caAuthorityService.getCaChainPem();
        byte[] bytes = chainPem.getBytes(StandardCharsets.UTF_8);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/x-pem-file"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ca-chain.crt\"")
                .body(bytes);
    }

    @PostMapping("/init")
    @PreAuthorize("hasRole('CA_ADMIN')")
    @Operation(summary = "Trigger on-token CA asymmetric key generation in HSM and output Subordinate CA CSR")
    public ResponseEntity<CaInitResponse> initCaKey(@Valid @RequestBody CaInitRequest request,
            @org.springframework.security.core.annotation.AuthenticationPrincipal com.pki.ca.security.UserPrincipal actor) throws Exception {
        CaInitResponse response = lifecycle.begin(request,actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/import-cert")
    @PreAuthorize("hasRole('CA_ADMIN')")
    @Operation(summary = "Import intermediate certificate signed by Root CA for independent approval of the Issuing CA")
    public ResponseEntity<CaResponse> importSignedCert(@Valid @RequestBody CaImportCertRequest request,
            @org.springframework.security.core.annotation.AuthenticationPrincipal com.pki.ca.security.UserPrincipal actor) throws Exception {
        CaResponse response = lifecycle.stage(request,actor);
        return ResponseEntity.ok(response);
    }
}
