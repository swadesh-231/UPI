package com.upi.packet;

import java.nio.ByteBuffer;
import java.security.KeyPair;
import java.util.Base64;

/** Builds packets that the phone app would never send, but an attacker with a registered phone could. */
public final class RawPackets {

    private RawPackets() {
    }

    /** A correctly signed and encrypted payment with any signing time, also one PaymentInstruction refuses. */
    public static String sealWithSignedAt(
            PaymentInstruction payment, long signedAtMillis, KeyPair phone, ServerKeys serverKeys) {
        byte[] bytes = payment.toBytes();
        ByteBuffer.wrap(bytes).putLong(bytes.length - Long.BYTES, signedAtMillis); // signedAt is the last field
        return Base64.getEncoder().encodeToString(
                PacketCrypto.seal(bytes, phone.getPrivate(), serverKeys.publicKey()));
    }
}
