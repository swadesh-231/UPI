package com.upi.mesh;

import java.util.UUID;

public record MeshPacket(UUID packetId, int ttl, int hops, String payload) {

    boolean canTravel() {
        return ttl > 0;
    }

    MeshPacket afterOneHop() {
        return new MeshPacket(packetId, ttl - 1, hops + 1, payload);
    }
}
