package com.upi.service.impl;

import com.upi.entity.MeshPacket;
import com.upi.entity.PaymentInstruction;
import com.upi.service.HybridCryptoService;
import com.upi.service.PacketFactory;
import com.upi.service.ServerKeyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PacketFactoryImpl implements PacketFactory {

    private final HybridCryptoService crypto;
    private final ServerKeyService serverKey;

    @Override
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
