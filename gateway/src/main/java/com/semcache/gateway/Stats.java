package com.semcache.gateway;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

@Component
public class Stats {
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();

    public void hit() { hits.incrementAndGet(); }
    public void miss() { misses.incrementAndGet(); }

    public void reset() {
        hits.set(0);
        misses.set(0);
    }

    public Map<String, Object> snapshot() {
        long h = hits.get();
        long m = misses.get();
        long total = h + m;
        return Map.of(
                "hits", h,
                "misses", m,
                "llmCalls", m,
                "totalRequests", total,
                "hitRate", total == 0 ? 0.0 : (double) h / total);
    }
}
