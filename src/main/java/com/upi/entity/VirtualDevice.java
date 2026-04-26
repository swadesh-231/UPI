package com.upi.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A simulated phone in the mesh. Holds packets it has seen.
 *
 * Not a Spring bean — instantiated by the mesh simulator per simulated phone.
 * In the real system this state would live on a physical Android device.
 */
@RequiredArgsConstructor
public class VirtualDevice {

    @Getter
    private final String deviceId;

    private final boolean hasInternet;

    private final Map<String, MeshPacket> heldPackets = new ConcurrentHashMap<>();

    public boolean hasInternet() {
        return hasInternet;
    }

    public void hold(MeshPacket packet) {
        heldPackets.putIfAbsent(packet.getPacketId(), packet);
    }

    public Collection<MeshPacket> getHeldPackets() {
        return heldPackets.values();
    }

    public boolean holds(String packetId) {
        return heldPackets.containsKey(packetId);
    }

    public int packetCount() {
        return heldPackets.size();
    }

    public void clear() {
        heldPackets.clear();
    }
}
