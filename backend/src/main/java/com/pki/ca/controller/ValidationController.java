package com.pki.ca.controller;

import com.fasterxml.jackson.databind.*;
import com.pki.ca.service.CertificateValidationService;
import com.pki.ca.service.CertificateValidationService.Result;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class ValidationController {
    private final CertificateValidationService validator;
    private final ObjectReader reader;
    private long since=System.nanoTime();
    private int count;

    public ValidationController(CertificateValidationService validator,ObjectMapper mapper) {
        this.validator=validator;
        reader=mapper.readerFor(Input.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }
    public record Input(String certificatePem,String purpose,String expectedDns) {}

    private synchronized boolean admit() {
        long now=System.nanoTime();
        if(now-since>=1_000_000_000L) {since=now;count=0;}
        return ++count<=50;
    }

    @PostMapping(value="/api/v1/validation/verify-cert",consumes={"application/json","application/pkix-cert"})
    public ResponseEntity<Result> validate(HttpServletRequest request) {
        if(!admit()) return ResponseEntity.status(429).body(CertificateValidationService.failure("RATE_LIMIT"));
        boolean der=MediaType.parseMediaType(request.getContentType()).getSubtype().equalsIgnoreCase("pkix-cert");
        int limit=der?16384:32768;
        try {
            byte[] bytes=request.getInputStream().readNBytes(limit+1);
            if(bytes.length>limit) return ResponseEntity.status(413).body(CertificateValidationService.failure("SIZE"));
            String purpose=null, dns=null;
            if(!der) {
                Input input=reader.readValue(bytes);
                if(input==null) throw new IllegalArgumentException();
                bytes=CertificateValidationService.decodePem(input.certificatePem());
                purpose=input.purpose();
                dns=input.expectedDns();
            }
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(validator.validate(bytes,purpose,dns));
        } catch(IOException | IllegalArgumentException malformed) {
            return ResponseEntity.badRequest().body(CertificateValidationService.failure("MALFORMED"));
        }
    }
}
