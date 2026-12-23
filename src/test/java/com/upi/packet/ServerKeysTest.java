package com.upi.packet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerKeysTest {

    @TempDir
    Path folder;

    @Test
    void aPacketSealedBeforeARestartCanBeReadAfterIt() throws IOException {
        Path file = folder.resolve("keys/server.key");
        ServerKeys beforeRestart = ServerKeys.loadOrCreate(file);
        PaymentInstruction payment = new PaymentInstruction(UUID.randomUUID(), "alice@demo", "bob@demo",
                BigDecimal.ONE, "1234", Instant.now());
        byte[] packet = PacketCrypto.seal(payment, DeviceKeys.generate().getPrivate(), beforeRestart.publicKey());

        ServerKeys afterRestart = ServerKeys.loadOrCreate(file);

        assertEquals(beforeRestart.keyId(), afterRestart.keyId());
        assertEquals(payment, PacketCrypto.open(packet, afterRestart).instruction());
    }

    @Test
    void refusesADamagedKeyFileInsteadOfReplacingIt() throws IOException {
        Path file = Files.writeString(folder.resolve("server.key"), "bm90IGEga2V5");

        assertThrows(IllegalArgumentException.class, () -> ServerKeys.loadOrCreate(file));
        assertEquals("bm90IGEga2V5", Files.readString(file));
    }

    @Test
    void ofTwoInstancesThatStartTogetherOnlyOneWritesTheKey() throws Exception {
        try (ExecutorService instances = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 200; round++) {
                Path file = folder.resolve("race-" + round + ".key");
                CyclicBarrier together = new CyclicBarrier(2);
                List<Future<Boolean>> created = new ArrayList<>();
                for (String key : List.of("first", "second")) {
                    created.add(instances.submit(() -> {
                        together.await();
                        return ServerKeys.createIfAbsent(file, key);
                    }));
                }
                boolean first = created.get(0).get();
                boolean second = created.get(1).get();

                assertTrue(first ^ second, "round " + round);
                assertEquals(first ? "first" : "second", Files.readString(file));
            }
        }
        try (Stream<Path> files = Files.list(folder)) {
            assertEquals(200, files.count(), "no temporary files are left");
        }
    }
}
