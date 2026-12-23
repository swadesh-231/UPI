package com.upi.packet;

import java.nio.ByteBuffer;
import java.security.KeyPair;
import java.util.Base64;

public final class RawPackets {

    private RawPackets() {
    }

    public static String sealWithSignedAt(
            PaymentInstruction payment, long signedAtMillis, KeyPair phone, ServerKeys serverKeys) {
        byte[] bytes = payment.toBytes();
        ByteBuffer.wrap(bytes).putLong(bytes.length - Long.BYTES, signedAtMillis);
        return Base64.getEncoder().encodeToString(
                PacketCrypto.seal(bytes, phone.getPrivate(), serverKeys.publicKey()));
    }
}
