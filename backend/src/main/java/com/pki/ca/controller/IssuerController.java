package com.pki.ca.controller;

import com.pki.ca.service.*;
import com.pki.ca.security.UserPrincipal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/issuers")
public class IssuerController {
    private final AuthorityLifecycle lifecycle;
    private final CaAuthorityService authorities;
    private final StatusService status;
    private final JdbcTemplate db;

    public IssuerController(AuthorityLifecycle lifecycle,CaAuthorityService authorities,StatusService status,JdbcTemplate db) {
        this.lifecycle=lifecycle;
        this.authorities=authorities;
        this.status=status;
        this.db=db;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER','AUDITOR')")
    public Map<String,Object> inventory() throws Exception {
        return Map.of("issuers",lifecycle.inventory(),"recovery",db.queryForMap(
            "select restricted,backup_time,restored_at from ca_control where id=1"));
    }

    @GetMapping("/{id}/affected")
    @PreAuthorize("hasAnyRole('CA_ADMIN','SECURITY_OFFICER','AUDITOR')")
    public List<Map<String,Object>> affected(@PathVariable long id) {
        return db.queryForList("select serial_number,status,not_after from certificates where ca_id=? order by id",id);
    }

    @GetMapping(value="/{id}/csr",produces="text/plain")
    @PreAuthorize("hasRole('CA_ADMIN') and !hasRole('AUDITOR')")
    public String csr(@PathVariable long id) {
        return db.queryForObject("select csr_pem from ca_authorities where id=? and status='PENDING_ROOT_SIGNATURE'",String.class,id);
    }

    @GetMapping(value="/{id}/issuer.der",produces="application/pkix-cert")
    public byte[] issuer(@PathVariable long id) throws Exception {
        var ca=authorities.byId(id);
        if(!Set.of("ACTIVE","RETIRING","RETIRED","COMPROMISED").contains(ca.getStatus().name()))
            throw new com.pki.ca.exception.ResourceNotFoundException("Issuer unavailable");
        return LeafIdentity.parse(ca.getCertificatePem()).getEncoded();
    }

    @GetMapping(value="/{id}/crl/current",produces="application/pkix-crl")
    public org.springframework.http.ResponseEntity<byte[]> current(@PathVariable long id) {
        var noStore=org.springframework.http.CacheControl.noStore();
        try { return org.springframework.http.ResponseEntity.ok().cacheControl(noStore).body(status.current(id)); }
        catch(RuntimeException unavailable) {
            return org.springframework.http.ResponseEntity.status(503).cacheControl(noStore).build();
        }
    }

    @GetMapping(value="/{id}/chain",produces="application/x-pem-file")
    public byte[] chain(@PathVariable long id) {
        var ca=authorities.byId(id);
        if(!Set.of("ACTIVE","RETIRING","RETIRED","COMPROMISED").contains(ca.getStatus().name()))
            throw new com.pki.ca.exception.ResourceNotFoundException("Issuer unavailable");
        return ca.getChainPem().getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }

    record Approval(String fingerprint) {}
    record Incident(String reason) {}
    @PostMapping("/{id}/activate")
    public void activate(@PathVariable long id,@RequestBody Approval input,@AuthenticationPrincipal UserPrincipal actor) throws Exception {
        lifecycle.activate(id,Objects.requireNonNullElse(input.fingerprint(),""),actor);
    }

    @PostMapping("/{id}/compromise")
    public void compromise(@PathVariable long id,@RequestBody Incident input,@AuthenticationPrincipal UserPrincipal actor) {
        lifecycle.compromise(id,Objects.requireNonNullElse(input.reason(),""),actor);
    }

    @PostMapping("/{id}/retire")
    public void retire(@PathVariable long id,@AuthenticationPrincipal UserPrincipal actor) {
        lifecycle.retire(id,actor);
    }

    @PostMapping("/{id}/abandon")
    public void abandon(@PathVariable long id,@AuthenticationPrincipal UserPrincipal actor) {
        lifecycle.abandon(id,actor);
    }
}