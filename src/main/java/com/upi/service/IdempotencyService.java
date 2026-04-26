package com.upi.service;

/**
 * Atomic claim-once cache. Production would back this with Redis SETNX + TTL —
 * same semantics, distributed.
 */
public interface IdempotencyService {

    /** True if this caller is the first to claim the hash. */
    boolean claim(String packetHash);

    int size();

    void clear();
}
