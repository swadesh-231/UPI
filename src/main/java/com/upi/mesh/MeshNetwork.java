package com.upi.mesh;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Simulated Bluetooth mesh. A phone can only reach the phones it is linked to, so a packet needs several rounds
 * to cross the network and usually arrives at more than one bridge.
 */
public class MeshNetwork {

    public record PhoneView(String name, boolean bridge, Set<String> linkedTo, int packets) {
    }

    public record Transfer(String from, String to) {
    }

    /** @param transfers the {@code delivered} ones, in order */
    public record GossipRound(int delivered, int lost, List<Transfer> transfers) {
    }

    public record Upload(String bridge, MeshPacket packet) {
    }

    private static final class Phone {
        final String name;
        final boolean bridge;
        final Set<Phone> links = new LinkedHashSet<>();
        final Map<UUID, MeshPacket> packets = new LinkedHashMap<>();
        /** Kept after an upload too, so a neighbour does not hand the same packet back. */
        final Set<UUID> seen = new HashSet<>();

        Phone(String name, boolean bridge) {
            this.name = name;
            this.bridge = bridge;
        }

        void receive(MeshPacket packet) {
            if (seen.add(packet.packetId())) {
                packets.put(packet.packetId(), packet);
            }
        }
    }

    private final Map<String, Phone> phones = new LinkedHashMap<>();
    private final double lossRate;
    private final RandomGenerator random;

    /** @param lossRate chance from 0 to 1 that one transfer between two phones fails */
    public MeshNetwork(double lossRate, RandomGenerator random) {
        if (!(lossRate >= 0 && lossRate <= 1)) {
            throw new IllegalArgumentException("lossRate must be between 0 and 1");
        }
        this.lossRate = lossRate;
        this.random = random;
    }

    /**
     * Four customers, four relays and three bridges. From phone-alice the bridges are 2, 3 and 3 hops away.
     */
    public static MeshNetwork demo(double lossRate, RandomGenerator random) {
        MeshNetwork mesh = new MeshNetwork(lossRate, random);
        for (String name : List.of("phone-alice", "phone-bob", "phone-carol", "phone-dave",
                "relay-1", "relay-2", "relay-3", "relay-4")) {
            mesh.addPhone(name, false);
        }
        for (String name : List.of("bridge-1", "bridge-2", "bridge-3")) {
            mesh.addPhone(name, true);
        }
        mesh.link("phone-alice", "relay-1");
        mesh.link("phone-alice", "relay-2");
        mesh.link("phone-bob", "relay-2");
        mesh.link("phone-carol", "relay-3");
        mesh.link("phone-dave", "relay-4");
        mesh.link("relay-1", "relay-3");
        mesh.link("relay-2", "relay-3");
        mesh.link("relay-2", "relay-4");
        mesh.link("relay-1", "bridge-1");
        mesh.link("relay-3", "bridge-2");
        mesh.link("relay-4", "bridge-3");
        return mesh;
    }

    public synchronized void addPhone(String name, boolean bridge) {
        if (phones.putIfAbsent(name, new Phone(name, bridge)) != null) {
            throw new IllegalArgumentException("Phone already exists: " + name);
        }
    }

    public synchronized void link(String first, String second) {
        Phone a = phone(first);
        Phone b = phone(second);
        a.links.add(b);
        b.links.add(a);
    }

    /** Puts a new packet on the phone of the person who is paying. */
    public synchronized void inject(String phoneName, MeshPacket packet) {
        phone(phoneName).receive(packet);
    }

    /** Every phone offers its packets to the phones it is linked to. A packet moves at most one hop per round. */
    public synchronized GossipRound gossip() {
        Map<Phone, List<MeshPacket>> atStart = new HashMap<>();
        phones.values().forEach(phone -> atStart.put(phone, List.copyOf(phone.packets.values())));
        List<Transfer> transfers = new ArrayList<>();
        int lost = 0;
        for (Phone from : phones.values()) {
            for (MeshPacket packet : atStart.get(from)) {
                if (!packet.canTravel()) {
                    continue;
                }
                for (Phone to : from.links) {
                    if (to.seen.contains(packet.packetId())) {
                        continue;
                    }
                    if (random.nextDouble() < lossRate) {
                        lost++;
                    } else {
                        to.receive(packet.afterOneHop());
                        transfers.add(new Transfer(from.name, to.name));
                    }
                }
            }
        }
        return new GossipRound(transfers.size(), lost, List.copyOf(transfers));
    }

    /** Everything the bridges could send now that they are online. The packets stay until {@link #uploaded}. */
    public synchronized List<Upload> pendingUploads() {
        List<Upload> uploads = new ArrayList<>();
        for (Phone phone : phones.values()) {
            if (phone.bridge) {
                phone.packets.values().forEach(packet -> uploads.add(new Upload(phone.name, packet)));
            }
        }
        return uploads;
    }

    /** The server gave a final answer, so the bridge can forget the packet. */
    public synchronized void uploaded(Upload upload) {
        phone(upload.bridge()).packets.remove(upload.packet().packetId());
    }

    public synchronized void clear() {
        phones.values().forEach(phone -> {
            phone.packets.clear();
            phone.seen.clear();
        });
    }

    public synchronized Collection<PhoneView> phones() {
        return phones.values().stream()
                .map(phone -> new PhoneView(phone.name, phone.bridge, linkNames(phone), phone.packets.size()))
                .toList();
    }

    private static Set<String> linkNames(Phone phone) {
        Set<String> names = new TreeSet<>();
        phone.links.forEach(link -> names.add(link.name));
        return names;
    }

    private Phone phone(String name) {
        Phone phone = phones.get(name);
        if (phone == null) {
            throw new IllegalArgumentException("Unknown phone: " + name);
        }
        return phone;
    }
}
