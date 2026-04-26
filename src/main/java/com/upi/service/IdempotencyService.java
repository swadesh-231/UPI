package com.upi.service;

import com.upi.config.MeshProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory idempotency cache. In production this would be Redis with SETNX +
 * TTL — same semantics, distributed across instances.
 *
 * Contract:
 *   - claim(hash) returns true on first call, false thereafter (within TTL)
 *   - atomic — concurrent claim() calls for the same hash, exactly one wins
 *
 * This is what kills the "three bridges deliver simultaneously" duplicate storm.
 * ConcurrentHashMap.putIfAbsent is the JVM-local equivalent of Redis SETNX.
 */
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final Map<String, Instant> seen = new ConcurrentHashMap<>();
    private final MeshProperties props;

    /** True if this caller is the first to claim the hash. */
    public boolean claim(String packetHash) {
        return seen.putIfAbsent(packetHash, Instant.now()) == null;
    }

    public int size() {
        return seen.size();
    }

    @Scheduled(fixedDelay = 60_000)
    public void evictExpired() {
        Instant cutoff = Instant.now().minusSeconds(props.getIdempotencyTtlSeconds());
        seen.entrySet().removeIf(e -> e.getValue().isBefore(cutoff));
    }

    public void clear() {
        seen.clear();
    }
}
