package com.pki.ca.ops;

import io.micrometer.core.instrument.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.ObjectProvider;

@Component
public class Signals {
    private final ObjectProvider<MeterRegistry> provider;
    private final ConcurrentMap<String,AtomicLong> gauges=new ConcurrentHashMap<>();
    private final ConcurrentMap<String,Long> recent=new ConcurrentHashMap<>();
    private final java.util.concurrent.ArrayBlockingQueue<Long> issuanceFailures=new java.util.concurrent.ArrayBlockingQueue<>(10000);

    public Signals(ObjectProvider<MeterRegistry> provider) { this.provider=provider; }
    public void gauge(String key,long value) {
        gauges.computeIfAbsent(key,k->provider.getObject().gauge("pki."+k,new AtomicLong())).set(value);
    }
    public void event(String code) {
        recent.put(code,System.nanoTime());
        if(code.equals("issuance") && !issuanceFailures.offer(System.nanoTime())) {
            issuanceFailures.poll();
            issuanceFailures.offer(System.nanoTime());
        }
        provider.getObject().counter("pki.failures","kind",code).increment();
    }
    public boolean recent(String code,long seconds) {
        Long last=recent.get(code);
        return last!=null && System.nanoTime()-last<TimeUnit.SECONDS.toNanos(seconds);
    }
    public int failures(long seconds) {
        long start=System.nanoTime()-TimeUnit.SECONDS.toNanos(seconds);
        issuanceFailures.removeIf(t->t<start);
        return issuanceFailures.size();
    }
    public void elapsed(String task,String outcome,long start) {
        provider.getObject().timer("pki.operation","operation",task,"outcome",outcome)
            .record(System.nanoTime()-start,TimeUnit.NANOSECONDS);
    }

    /** Fixed, internal metric families only. Never export arbitrary application labels. */
    public String exposition() {
        var registry=provider.getObject();
        var out=new StringBuilder();
        new TreeMap<>(gauges).forEach((name,g)->out.append("pki_").append(name.replace('.','_')).append(' ').append(g.get()).append('\n'));
        for(var timer:registry.find("pki.operation").timers()) {
            String labels="{operation=\""+timer.getId().getTag("operation")+"\",outcome=\""+timer.getId().getTag("outcome")+"\"} ";
            out.append("pki_operation_seconds_count").append(labels).append(timer.count()).append('\n');
            out.append("pki_operation_seconds_sum").append(labels).append(timer.totalTime(TimeUnit.SECONDS)).append('\n');
        }
        for(var counter:registry.find("pki.failures").counters())
            out.append("pki_failures_total{kind=\"").append(counter.getId().getTag("kind")).append("\"} ").append(counter.count()).append('\n');
        for(String field:List.of("active","idle","pending","max")) {
            var readings=registry.find("hikaricp.connections."+field).gauges();
            if(!readings.isEmpty()) out.append("pki_pool_").append(field).append(' ')
                .append(readings.stream().mapToDouble(Gauge::value).sum()).append('\n');
        }
        return out.toString();
    }
}
