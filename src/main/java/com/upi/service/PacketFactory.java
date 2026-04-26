package com.upi.service;

import com.upi.crypto.HybridCryptoService;
import com.upi.crypto.ServerKeyHolder;
import com.upi.model.MeshPacket;
import com.upi.model.PaymentInstruction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Factory for fully-built MeshPacket instances — i.e. encrypts the
 * PaymentInstruction with the server's public key and wraps it in a
 * MeshPacket envelope with TTL/createdAt set.
 *
 * In a real Android client this exact code would run on the phone; here it
 * runs server-side under /api/demo/send to simulate the sender.
 */
@Component
@RequiredArgsConstructor
public class PacketFactory {

    private final HybridCryptoService crypto;
    private final ServerKeyHolder serverKey;

    public MeshPacket create(String senderVpa, String receiverVpa,
                             BigDecimal amount, String pin, int ttl) throws Exception {
        PaymentInstruction instruction = PaymentInstruction.builder()
                .senderVpa(senderVpa)
                .receiverVpa(receiverVpa)
                .amount(amount)
                .pinHash(sha256Hex(pin))
                .nonce(UUID.randomUUID().toString())
                .signedAt(Instant.now().toEpochMilli())
                .build();

        String ciphertext = crypto.encrypt(instruction, serverKey.getPublicKey());

        return MeshPacket.builder()
                .packetId(UUID.randomUUID().toString())
                .ttl(ttl)
                .createdAt(Instant.now().toEpochMilli())
                .ciphertext(ciphertext)
                .build();
    }

    private String sha256Hex(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(md.digest(input.getBytes()));
    }
}
