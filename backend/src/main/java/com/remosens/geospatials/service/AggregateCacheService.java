package com.remosens.geospatials.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Short-lived cache for already-suppressed public DTOs.
 *
 * <p>Only privacy-safe responses are stored. A generation counter is advanced on any
 * consent or geography mutation, which invalidates every cached key. Public queries
 * also re-check database eligibility, so a stale entry can never resurrect a revoked
 * member.</p>
 */
@Component
public class AggregateCacheService {

    private final Duration ttl;
    private final AtomicLong generation = new AtomicLong();
    private final Map<String, Entry> cache = new ConcurrentHashMap<>();

    public AggregateCacheService(@Value("${app.map.cache.ttl-seconds:60}") long ttlSeconds) {
        this.ttl = Duration.ofSeconds(Math.max(1, ttlSeconds));
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key, Supplier<T> loader) {
        String effectiveKey = generation.get() + ":" + key;
        Entry entry = cache.get(effectiveKey);
        Instant now = Instant.now();
        if (entry != null && entry.expiresAt.isAfter(now)) {
            return (T) entry.value;
        }

        T value = loader.get();
        cache.put(effectiveKey, new Entry(value, now.plus(ttl)));
        prune(now);
        return value;
    }

    public void invalidate() {
        generation.incrementAndGet();
        cache.clear();
    }

    public long generation() {
        return generation.get();
    }

    private void prune(Instant now) {
        if (cache.size() < 256) {
            return;
        }
        cache.entrySet().removeIf(entry -> !entry.getValue().expiresAt.isAfter(now));
    }

    private record Entry(Object value, Instant expiresAt) {
    }
}
