package com.pki.ca.ops;

import org.aspectj.lang.*;
import org.aspectj.lang.annotation.*;
import org.springframework.stereotype.Component;
import com.pki.ca.exception.HsmOperationException;
import org.bouncycastle.cert.ocsp.*;
import org.springframework.beans.factory.ObjectProvider;
import org.slf4j.*;

@Aspect
@org.springframework.core.annotation.Order(100)
@Component
public class OperationAdvice {
    // Acquire before transaction advice. Reserve capacity for publication and journal writes.
    private final java.util.concurrent.Semaphore issuance = new java.util.concurrent.Semaphore(3);
    private final java.util.concurrent.Semaphore responses = new java.util.concurrent.Semaphore(4);
    private final ObjectProvider<Signals> signals;
    private final ObjectProvider<AuditGuard> audit;
    private final ObjectProvider<AlertStore> store;

    public OperationAdvice(ObjectProvider<Signals> signals,ObjectProvider<AuditGuard> audit,ObjectProvider<AlertStore> store) {
        this.signals=signals; this.audit=audit; this.store=store;
    }

    @Around("execution(* com.pki.ca.service.CaIssuanceService.issueCertificate(..)) || "+
        "execution(* com.pki.ca.service.EnrollmentService.submitEnrollmentRequest(..)) || "+
        "execution(* com.pki.ca.service.EnrollmentService.approveRequest(..)) || "+
        "execution(* com.pki.ca.service.AuthorityLifecycle.activate(..)) || "+
        "execution(* com.pki.ca.service.AuthorityLifecycle.begin(..)) || "+
        "execution(* com.pki.ca.service.AuthorityLifecycle.stage(..)) || "+
        "execution(* com.pki.ca.service.AuthorityLifecycle.compromise(..)) || "+
        "execution(* com.pki.ca.service.AuthorityLifecycle.retire(..)) || "+
        "execution(* com.pki.ca.service.AuthorityLifecycle.abandon(..)) || "+
        "execution(* com.pki.ca.controller.LifecycleController.revoke(..)) || "+
        "execution(* com.pki.ca.service.StatusService.generate(..)) || "+
        "execution(* com.pki.ca.service.StatusService.publishIfDue(..)) || "+
        "execution(* com.pki.ca.service.StatusService.refreshIssuer(..)) || "+
        "execution(* com.pki.ca.service.StatusService.respond(..)) || "+
        "execution(* com.pki.ca.service.ExpirationService.expire(..)) || "+
        "execution(* com.pki.ca.service.CrlPublication.tick(..)) || "+
        "execution(* com.pki.ca.crypto.Pkcs11HsmAdapter.generateKeyPairOnToken(..))")
    public Object measure(ProceedingJoinPoint point) throws Throwable {
        long start=System.nanoTime();
        String task=switch(point.getSignature().getName()) {
            case "issueCertificate" -> "issuance";
            case "submitEnrollmentRequest" -> "enrollment";
            case "approveRequest" -> "approval";
            case "activate" -> "activation";
            case "begin","stage","compromise","retire","abandon" -> point.getSignature().getName();
            case "revoke" -> "revocation";
            case "respond" -> "ocsp";
            case "expire" -> "expiration";
            case "tick" -> "publication";
            case "generateKeyPairOnToken" -> "keygen";
            default -> "crl";
        };
        String outcome="failed";
        var gate=switch(task) {
            case "issuance" -> issuance;
            case "ocsp" -> responses;
            default -> null;
        };
        boolean admitted=gate==null || gate.tryAcquire();
        try {
            if(!admitted) throw new HsmOperationException("Signing capacity busy","PKI-50003");
            if(java.util.Set.of("issuance","activation","ocsp","crl","begin","stage").contains(task)) audit.getObject().verify();
            Object result=point.proceed();
            if(result instanceof com.pki.ca.dto.response.EnrollmentResponse enrollment)
                MDC.put("workflow","request-"+enrollment.getRequestId());
            if(result instanceof com.pki.ca.dto.response.CertificateResponse issued)
                MDC.put("workflow","request-"+issued.getRequestId());
            if(result instanceof com.pki.ca.dto.response.CaInitResponse pending)
                MDC.put("workflow","issuer-"+pending.getCaId());
            if(result instanceof com.pki.ca.dto.response.CaResponse issuer)
                MDC.put("workflow","issuer-"+issuer.getId());
            if(result==null && point.getArgs().length>0 && point.getArgs()[0] instanceof Long issuer)
                MDC.put("workflow","issuer-"+issuer);
            outcome="ok";
            if(task.equals("crl") && Long.valueOf(0).equals(result)) outcome="unchanged";
            if(task.equals("ocsp")) {
                int status=new OCSPResp((byte[])result).getStatus();
                outcome=switch(status) { case 0 -> "ok"; case 1 -> "malformed"; case 6 -> "unauthorized"; default -> "failed"; };
            }
            if(task.equals("publication")) {
                String state=((com.pki.ca.service.CrlPublication)point.getTarget()).tickOutcome();
                outcome=state;
            }
            return result;
        } catch(Throwable failure) {
            outcome=!admitted?"busy":failure instanceof HsmOperationException?"hsm":
                failure instanceof org.springframework.dao.DataAccessException?"database":
                failure instanceof com.pki.ca.exception.BadRequestException?"policy":"failed";
            throw failure;
        } finally {
            if(admitted && gate!=null) gate.release();
            try {
                var s=signals.getObject();
                if(!admitted) s.event("capacity");
                s.elapsed(task,outcome,start);
                boolean bad=java.util.Set.of("failed","hsm","database","policy").contains(outcome);
                if(bad) s.event(task);
                if(task.equals("expiration") || task.equals("publication") && !outcome.equals("skipped")) store.getObject().job(task,!bad);
                MDC.put("operation",task);
                MDC.put("outcome",outcome);
                LoggerFactory.getLogger(getClass()).atLevel(bad?org.slf4j.event.Level.WARN:org.slf4j.event.Level.INFO)
                    .log("PKI operation {}",outcome);
            } catch(RuntimeException ignored) {
                LoggerFactory.getLogger(getClass()).warn("Operation telemetry unavailable");
            } finally { MDC.remove("operation"); MDC.remove("outcome"); }
        }
    }
}
