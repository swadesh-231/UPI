package com.upi.service.impl;

import com.upi.config.MeshProperties;
import com.upi.service.IdempotencyService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class IdempotencyServiceImpl implements IdempotencyService {

    private final Map<String, Instant> seen = new ConcurrentHashMap<>();
    private final MeshProperties props;

    @Override
    public boolean claim(String packetHash) {
        return seen.putIfAbsent(packetHash, Instant.now()) == null;
    }

    @Override
    public int size() {
        return seen.size();
    }

    @Scheduled(fixedDelay = 60_000)
    public void evictExpired() {
        Instant cutoff = Instant.now().minusSeconds(props.getIdempotencyTtlSeconds());
        seen.entrySet().removeIf(e -> e.getValue().isBefore(cutoff));
    }

    @Override
    public void clear() {
        seen.clear();
    }
}
