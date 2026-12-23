package com.upi.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MeshNetworkTest {

    @Test
    void aPacketFromAliceNeedsSeveralHopsAndReachesAllThreeBridges() {
        MeshNetwork mesh = MeshNetwork.demo(0, new Random(1));
        mesh.inject("phone-alice", packet(5));

        mesh.gossip();
        assertEquals(List.of(), mesh.pendingUploads());
        mesh.gossip();
        assertEquals(List.of("bridge-1 after 2 hops"), arrivals(mesh));
        mesh.gossip();
        assertEquals(List.of("bridge-1 after 2 hops", "bridge-2 after 3 hops", "bridge-3 after 3 hops"),
                arrivals(mesh));
    }

    @Test
    void aRoundReportsWhoPassedAPacketToWhom() {
        MeshNetwork mesh = MeshNetwork.demo(0, new Random(1));
        mesh.inject("phone-alice", packet(5));
        for (int round = 0; round < 5; round++) {
            mesh.gossip(); // now every phone still holds the first packet
        }
        mesh.inject("phone-alice", packet(5));

        MeshNetwork.GossipRound round = mesh.gossip();

        assertEquals(2, round.delivered());
        assertEquals(List.of(new MeshNetwork.Transfer("phone-alice", "relay-1"),
                new MeshNetwork.Transfer("phone-alice", "relay-2")), round.transfers());
    }

    @Test
    void aPacketStopsWhenItsTtlIsUsedUp() {
        MeshNetwork mesh = MeshNetwork.demo(0, new Random(1));
        mesh.inject("phone-alice", packet(1));

        for (int round = 0; round < 10; round++) {
            mesh.gossip();
        }

        assertEquals(List.of(), mesh.pendingUploads());
    }

    @Test
    void phonesKeepTryingWhenTransfersFail() {
        MeshNetwork mesh = MeshNetwork.demo(0.5, new Random(42));
        mesh.inject("phone-alice", packet(5));

        int lost = 0;
        for (int round = 0; round < 30; round++) {
            lost += mesh.gossip().lost();
        }

        assertTrue(lost > 0);
        assertEquals(3, mesh.pendingUploads().size());
    }

    @Test
    void aBridgeKeepsAPacketUntilTheServerAnsweredAndNeverTakesItTwice() {
        MeshNetwork mesh = MeshNetwork.demo(0, new Random(1));
        mesh.inject("phone-alice", packet(5));
        for (int round = 0; round < 3; round++) {
            mesh.gossip();
        }
        assertEquals(3, mesh.pendingUploads().size());
        assertEquals(3, mesh.pendingUploads().size());

        mesh.pendingUploads().forEach(mesh::uploaded);
        mesh.gossip();

        assertEquals(List.of(), mesh.pendingUploads());
    }

    private static MeshPacket packet(int ttl) {
        return new MeshPacket(UUID.randomUUID(), ttl, 0, "sealed");
    }

    private static List<String> arrivals(MeshNetwork mesh) {
        return mesh.pendingUploads().stream()
                .map(upload -> upload.bridge() + " after " + upload.packet().hops() + " hops").toList();
    }
}
