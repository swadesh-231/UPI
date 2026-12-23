package com.upi.packet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.security.KeyPair;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PacketCryptoTest {

    private static final ServerKeys SERVER = ServerKeys.generate();
    private static final KeyPair ALICE = DeviceKeys.generate();

    private final PaymentInstruction payment = new PaymentInstruction(UUID.randomUUID(), "alice@demo", "bob@demo",
            new BigDecimal("250"), "1234", Instant.now());

    @Test
    void serverReadsExactlyWhatThePhoneSealed() {
        SignedPayment opened = PacketCrypto.open(seal(ALICE), SERVER);

        assertEquals(payment, opened.instruction());
        assertTrue(opened.isSignedBy(ALICE.getPublic()));
    }

    @Test
    void anyoneCanEncryptButOnlyAlicesPhoneCanSignForAlice() {
        KeyPair attacker = DeviceKeys.generate();

        SignedPayment forged = PacketCrypto.open(seal(attacker), SERVER);

        assertFalse(forged.isSignedBy(ALICE.getPublic()));
    }

    @Test
    void changingAnySingleByteMakesThePacketUnreadable() {
        byte[] packet = seal(ALICE);
        for (int i = 0; i < packet.length; i++) {
            byte[] changed = packet.clone();
            changed[i] ^= 1;
            assertThrows(PacketException.class, () -> PacketCrypto.open(changed, SERVER), "byte " + i);
        }
    }

    @Test
    void everyShortenedPacketIsUnreadable() {
        byte[] packet = seal(ALICE);
        for (int length = 0; length < packet.length; length++) {
            byte[] shortened = Arrays.copyOf(packet, length);
            assertThrows(PacketException.class, () -> PacketCrypto.open(shortened, SERVER));
        }
    }

    @Test
    void aPacketForAnotherServerKeyGetsAClearError() {
        PacketException e = assertThrows(PacketException.class,
                () -> PacketCrypto.open(seal(ALICE), ServerKeys.generate()));

        assertEquals(PacketException.Reason.UNKNOWN_SERVER_KEY, e.reason());
    }

    @Test
    void sealingTwiceGivesDifferentBytesButTheSamePayment() {
        byte[] first = seal(ALICE);
        byte[] second = seal(ALICE);

        assertFalse(Arrays.equals(first, second));
        assertEquals(PacketCrypto.open(first, SERVER).instruction().paymentId(),
                PacketCrypto.open(second, SERVER).instruction().paymentId());
    }

    private byte[] seal(KeyPair device) {
        return PacketCrypto.seal(payment, device.getPrivate(), SERVER.publicKey());
    }
}
