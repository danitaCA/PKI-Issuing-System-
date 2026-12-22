package com.pki.ca.ops;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/** Opt-in local workload instrumentation. No request data or per-user labels. */
public final class WorkTimings {
    private static final boolean ON = Boolean.getBoolean("pki.bench.timings");
    private static final ConcurrentHashMap<String,Counter> totals = new ConcurrentHashMap<>();
    private record Counter(LongAdder count, LongAdder nanos) {}
    private WorkTimings() {}
    public static long start() { return ON ? System.nanoTime() : 0; }
    public static long end(String stage, long start) {
        if (!ON) return 0;
        long now = System.nanoTime();
        var counter = totals.computeIfAbsent(stage, ignored -> new Counter(new LongAdder(), new LongAdder()));
        counter.nanos.add(now-start);
        counter.count.increment();
        return now;
    }
    public static void print() {
        totals.forEach((stage,c) -> System.out.printf(java.util.Locale.ROOT,
            "STAGE %s %d %.4f%n", stage, c.count.sum(), c.nanos.sum()/1e6/Math.max(1,c.count.sum())));
    }
}
