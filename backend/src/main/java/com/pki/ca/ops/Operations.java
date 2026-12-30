package com.pki.ca.ops;

import com.pki.ca.crypto.*;
import com.pki.ca.service.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.boot.actuate.health.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component("operationsHealthIndicator")
public class Operations implements HealthIndicator {
    private final JdbcTemplate db;
    private final CryptoProvider crypto;
    private final CaAuthorityService authorities;
    private final StatusService status;
    private final Signals metrics;
    private final AuditGuard audit;
    private final AlertStore alerts;
    private final Clock clock;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("pki-sample").factory());
    private final AtomicBoolean busy=new AtomicBoolean();
    private volatile Map<String,Object> latest=Map.of("state","UNKNOWN");
    private volatile boolean lostDatabase;
    private volatile boolean lostSampler;
    private final Instant started=Instant.now();
    private volatile String phase="DATABASE";
    @Value("${app.ops.timeout-ms:4000}") private long timeout=4000;
    @Value("${app.ops.stale-seconds:90}") private long stale=90;
    @Value("${app.ops.backup-hours:24}") private int backupHours=24;
    @Value("${app.ops.crl-warning-seconds:600}") private long crlWarning=600;
    @Value("${app.ops.propagation-seconds:60}") private long maxLag=60;
    @Value("${app.ops.cooldown-seconds:30}") private long cooldown=30;
    @Value("${app.ops.failure-window-seconds:300}") private long window=300;
    @Value("${app.ops.issuance-failures:3}") private int threshold=3;
    @Value("${app.ca.warning-days:90}") private int warningDays=90;
    @Value("${app.crl.enabled:true}") private boolean automatic=true;
    @Value("${app.ops.job-stale-seconds:180}") private long jobStale=180;

    public Operations(JdbcTemplate db,CryptoProvider crypto,CaAuthorityService authorities,StatusService status,
            Signals metrics,AuditGuard audit,AlertStore alerts,Clock clock) {
        this.db=db; this.crypto=crypto; this.authorities=authorities; this.status=status;
        this.metrics=metrics; this.audit=audit; this.alerts=alerts; this.clock=clock;
    }

    @jakarta.annotation.PreDestroy public void shutdown() { worker.shutdownNow(); }

    public Map<String,Object> snapshot() {
        var copy=new LinkedHashMap<>(latest);
        if(copy.get("sampled") instanceof Instant at && !at.plusSeconds(stale).isAfter(clock.instant())) {
            copy.put("state","STALE");
            copy.put("ready",false);
        }
        return copy;
    }

    public Health health() { return Boolean.TRUE.equals(snapshot().get("ready"))?Health.up().build():Health.down().build(); }

    @Scheduled(fixedDelayString="${app.ops.period-ms:30000}",initialDelayString="${app.ops.initial-ms:10000}",
        scheduler="operationsScheduler")
    public void refresh() {
        if(!busy.compareAndSet(false,true)) return;
        phase="DATABASE";
        // Cancellation can happen before collect starts. The executor must still
        // release admission, but only after any already-running probe has exited.
        var future=new FutureTask<Map<String,Object>>(this::collect);
        try {
            worker.execute(()->{
                try { future.run(); }
                finally { busy.set(false); }
            });
        } catch(RejectedExecutionException stopped) {
            busy.set(false);
            throw stopped;
        }
        try { latest=future.get(Math.max(1,Math.min(timeout,10000)),TimeUnit.MILLISECONDS); }
        catch(Exception failure) {
            future.cancel(true);
            boolean database=phase.equals("DATABASE") || failure.getCause() instanceof org.springframework.dao.DataAccessException;
            lostDatabase|=database;
            lostSampler=true;
            latest=Map.of("state","UNAVAILABLE","sampled",clock.instant(),"ready",false,
                "database",database?"UNAVAILABLE":"UNKNOWN","failedCheck",phase);
            metrics.event(database?"database":"sampler");
            metrics.gauge("ready",0);
            org.slf4j.LoggerFactory.getLogger(getClass()).error("Dependency sample failed");
            if(failure instanceof InterruptedException) Thread.currentThread().interrupt();
        }
    }

    private long count(String sql,Object... args) { return db.queryForObject(sql,Long.class,args); }

    private Map<String,Object> collect() {
        var now=LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);
        var result=new LinkedHashMap<String,Object>();
        var issues=new LinkedHashSet<String>();
        boolean restricted=count("select restricted from ca_control where id=1")!=0;
        if(lostDatabase) alerts.observe("DATABASE_UNAVAILABLE",true,true,cooldown);
        lostDatabase=false;
        if(lostSampler) {
            alerts.job("monitor",false);
            lostSampler=false;
        }
        result.put("database","HEALTHY");
        if(restricted) issues.add("RECOVERY_INCONSISTENT");
        phase="AUDIT";
        try {
            var proof=audit.verify();
            result.put("audit",proof==null?"UNKNOWN":proof.pending()==0?"VERIFIED":"UNSEALED_TAIL");
            if(proof!=null) result.put("checkpoint",proof);
        } catch(RuntimeException failure) {
            issues.add("AUDIT_INTEGRITY");
            metrics.event("audit");
            result.put("audit","FAILED");
        }
        phase="HSM";
        boolean token=crypto instanceof Pkcs11HsmAdapter && crypto.isHsmAvailable();
        if(!token) issues.add("HSM_UNAVAILABLE");
        if(crypto instanceof Pkcs11HsmAdapter h && h.authenticationFailed()) issues.add("HSM_AUTH_FAILED");
        result.put("hsm",token?"HEALTHY":"UNAVAILABLE");
        var issuers=new ArrayList<Map<String,Object>>();
        boolean active=false;
        long minFresh=Long.MAX_VALUE;
        for(var row:db.queryForList("select id,ca_name,status,created_at,not_after from ca_authorities order by id")) {
            var ca=authorities.byId(((Number)row.get("id")).longValue());
            issuers.add(row);
            if(!ca.getStatus().servesStatus()) continue;
            boolean key=false;
            try {
                key=token && ((Pkcs11HsmAdapter)crypto).probe(ca.getHsmKeyAlias(),LeafIdentity.parse(ca.getCertificatePem()).getPublicKey());
            } catch(Exception ignored) { key=false; }
            boolean valid=!now.isBefore(ca.getNotBefore()) && now.isBefore(ca.getNotAfter());
            row.put("keyAvailable",key);
            if(!key) issues.add("KEY_UNAVAILABLE");
            if(ca.getStatus()==com.pki.ca.enums.CaStatus.ACTIVE) {
                var end=ca.getCreatedAt().plusDays(authorities.cryptoperiodDays());
                active=key && valid && now.isBefore(end);
                if(!end.isAfter(now.plusDays(warningDays))) issues.add("KEY_RETIREMENT");
                if(!ca.getNotAfter().isAfter(now.plusDays(warningDays))) issues.add("CA_EXPIRY");
            }
            boolean ocsp=key && valid && now.plusMinutes(5).isBefore(ca.getNotAfter()) && !metrics.recent("ocsp",window);
            row.put("ocsp",ocsp?"ELIGIBLE":"UNAVAILABLE");
            if(!ocsp) issues.add("OCSP_FAILURE");
            phase="PUBLICATION";
            var next=db.queryForObject("select max(next_update) from crl_records where ca_id=?",LocalDateTime.class,ca.getId());
            if(next!=null) {
                long remaining=Duration.between(now,next).getSeconds();
                minFresh=Math.min(minFresh,remaining);
                row.put("remainingSeconds",remaining);
                if(remaining>0 && remaining<=crlWarning) issues.add("CRL_EXPIRING");
            }
            try { status.current(ca.getId()); row.put("crl","CURRENT"); }
            catch(RuntimeException unavailable) { row.put("crl","STALE"); issues.add("CRL_STALE"); }
        }
        if(!active) issues.add("CA_UNAVAILABLE");
        if(issues.contains("AUDIT_INTEGRITY") || restricted)
            for(var issuer:issuers) if(issuer.containsKey("ocsp")) issuer.put("ocsp","BLOCKED");
        result.put("issuers",issuers);
        phase="DATABASE";
        var numbers=new LinkedHashMap<String,Long>();
        numbers.put("enrollment",count("select count(*) from enrollment_requests"));
        numbers.put("pending",count("select count(*) from enrollment_requests where status='PENDING_REVIEW'"));
        numbers.put("issued",count("select count(*) from certificates"));
        for(String state:List.of("ACTIVE","EXPIRED","REVOKED"))
            numbers.put(state.toLowerCase(Locale.ROOT),count("select count(*) from certificates where status=?",state));
        long backlog=count("select count(*) from signing_journal j left join certificates c on c.request_id=j.request_id and c.ca_id=j.ca_id where c.id is null or j.signed_pem is null");
        numbers.put("journal",backlog);
        if(backlog>0) issues.add("JOURNAL_BACKLOG");
        var pending=db.queryForObject("""
            select min(r.revocation_date) from revocation_records r where not exists
            (select 1 from crl_records c where c.ca_id=r.ca_id and c.created_at>=r.revocation_date
             and c.revoked_entries_count=(select count(*) from revocation_records v where v.ca_id=r.ca_id))
            """,LocalDateTime.class);
        long delay=pending==null?0:Math.max(0,Duration.between(pending,now).getSeconds());
        numbers.put("propagation.seconds",delay);
        if(delay>maxLag) issues.add("REVOCATION_LAG");
        long age=backupAge(db,now);
        numbers.put("backup.age.seconds",age);
        if(backupOverdue(age,backupHours)) issues.add("BACKUP_OVERDUE");
        if(count("select count(*) from ops_backup where result='INVALID'")>0) issues.add("BACKUP_INTEGRITY");
        if(count("select count(*) from ops_backup where result='FAILED' or (result='STARTED' and started_at<?)",now.minusHours(1))>0)
            issues.add("BACKUP_FAILED");
        if(metrics.failures(window)>=threshold) issues.add("ISSUANCE_FAILURES");
        if(metrics.recent("capacity",window)) issues.add("SIGNING_BUSY");
        if(metrics.recent("hsm",window)) issues.add("HSM_OPERATION");
        if(metrics.recent("denied",window)) issues.add("ADMIN_DENIED");
        if(metrics.recent("crl",window)) issues.add("CRL_PUBLICATION");
        if(metrics.recent("sampler",window)) issues.add("SAMPLER_FAILED");
        if(count("select count(*) from ops_job where (failures>0 or last_run<?) and (name<>'publication' or ?=1)",
                now.minusSeconds(jobStale),automatic?1:0)>0) issues.add("JOB_FAILED");
        if(clock.instant().isAfter(started.plusSeconds(jobStale)) &&
                count("select count(*) from ops_job where last_run is null and (name<>'publication' or ?=1)",automatic?1:0)>0)
            issues.add("JOB_FAILED");
        numbers.put("crl.remaining.seconds",minFresh==Long.MAX_VALUE?-1:minFresh);
        numbers.put("backup.verified",age<0?0L:1L);
        numbers.put("hsm.available",token?1L:0L);
        boolean ready=active && !restricted && !issues.contains("AUDIT_INTEGRITY") && backlog==0;
        numbers.put("ready",ready?1L:0L);
        numbers.put("sample.unixtime",clock.instant().getEpochSecond());
        numbers.forEach(metrics::gauge);
        result.put("counts",numbers);
        result.put("ready",ready);
        result.put("sampled",clock.instant());
        result.put("state",!ready?"UNAVAILABLE":issues.isEmpty() && !"UNKNOWN".equals(result.get("audit"))?"HEALTHY":"DEGRADED");
        result.put("conditions",issues);
        for(String issue:issues) alerts.observe(issue,true,!WARNINGS.contains(issue),cooldown);
        for(String source:db.queryForList("select source from ops_alert where state<>'RESOLVED'",String.class))
            if(!issues.contains(source)) alerts.observe(source,false,false,cooldown);
        alerts.job("monitor",true);
        return result;
    }

    public static boolean backupOverdue(long age,int hours) {
        return age<0 || age>=hours*3600L;
    }

    public static long backupAge(JdbcTemplate db,LocalDateTime now) {
        var backup=db.queryForObject("select max(started_at) from ops_backup where result='VERIFIED' and verified_at>=started_at and verified_at<=?",
            LocalDateTime.class,now);
        return backup==null?-1:Duration.between(backup,now).getSeconds();
    }

    private static final Set<String> WARNINGS=Set.of("ADMIN_DENIED","CA_EXPIRY","KEY_RETIREMENT","CRL_EXPIRING","BACKUP_OVERDUE");
}
