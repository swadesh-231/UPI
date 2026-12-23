package com.upi.mesh;

import java.util.UUID;

/**
 * What phones pass to each other. Relays can read and change everything here except the content of
 * {@code payload}, so the server uses these fields only for information, never for a decision.
 */
public record MeshPacket(UUID packetId, int ttl, int hops, String payload) {

    boolean canTravel() {
        return ttl > 0;
    }

    MeshPacket afterOneHop() {
        return new MeshPacket(packetId, ttl - 1, hops + 1, payload);
    }
}
