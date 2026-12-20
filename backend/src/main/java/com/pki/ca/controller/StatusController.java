package com.pki.ca.controller;

import com.pki.ca.service.StatusService;
import com.pki.ca.service.CrlPublication;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.*;
import org.bouncycastle.cert.ocsp.OCSPRespBuilder;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class StatusController {
    private final StatusService service;
    private final CrlPublication publication;
    public StatusController(StatusService service,CrlPublication publication) {
        this.service=service;
        this.publication=publication;
    }

    @GetMapping("/crl/status")
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER','AUDITOR')")
    public Map<String,Object> crlHealth() { return publication.health(); }

    @PostMapping(value="/ocsp",consumes="application/ocsp-request",produces="application/ocsp-response")
    public ResponseEntity<byte[]> ocsp(HttpServletRequest http) throws Exception {
        byte[] result;
        try {
            result = service.respond(http.getInputStream().readNBytes(16385));
        } catch (Exception unavailable) {
            result = StatusService.error(OCSPRespBuilder.TRY_LATER);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }

    @GetMapping(value="/crl/current",produces="application/pkix-crl")
    public ResponseEntity<byte[]> current() {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.current());
        } catch (RuntimeException unavailable) {
            return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).build();
        }
    }

    @PostMapping("/crl/generate")
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER') and !hasRole('AUDITOR')")
    public long generate(Principal actor) throws Exception { return publication.run(actor.getName()); }

    @GetMapping("/crl/history")
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER','AUDITOR')")
    public List<Map<String,Object>> history() { return service.history(); }

    @GetMapping("/ocsp/status")
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER','AUDITOR')")
    public Map<String,Boolean> status() {
        try { return Map.of("signerAvailable",service.available()); }
        catch (RuntimeException e) { return Map.of("signerAvailable",false); }
    }
}
