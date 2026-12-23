package com.upi.packet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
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
}
