package com.upi.service.impl;

import com.upi.config.MeshProperties;
import com.upi.dto.IngestResult;
import com.upi.entity.MeshPacket;
import com.upi.entity.PaymentInstruction;
import com.upi.entity.Transaction;
import com.upi.service.BridgeIngestionService;
import com.upi.service.HybridCryptoService;
import com.upi.service.IdempotencyService;
import com.upi.service.SettlementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Facade over crypto + idempotency + settlement.
 * Pipeline:
 *   1. SHA-256 the ciphertext (idempotency key).
 *   2. Atomic claim — duplicates short-circuit.
 *   3. Decrypt — auth-tag failure rejects as INVALID.
 *   4. Freshness window check (signedAt vs now).
 *   5. Hand off to SettlementService.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BridgeIngestionServiceImpl implements BridgeIngestionService {

    private final HybridCryptoService crypto;
    private final IdempotencyService idempotency;
    private final SettlementService settlement;
    private final MeshProperties props;

    @Override
    public IngestResult ingest(MeshPacket packet, String bridgeNodeId, int hopCount) {
        try {
            String packetHash = crypto.hashCiphertext(packet.getCiphertext());

            if (!idempotency.claim(packetHash)) {
                log.info("DUPLICATE packet {}... from bridge {} — dropped",
                        packetHash.substring(0, 12), bridgeNodeId);
                return IngestResult.duplicate(packetHash);
            }

            PaymentInstruction instruction;
            try {
                instruction = crypto.decrypt(packet.getCiphertext());
            } catch (Exception e) {
                log.warn("Decryption failed for packet {}...: {}",
                        packetHash.substring(0, 12), e.getMessage());
                return IngestResult.invalid(packetHash, "decryption_failed");
            }

            long ageSeconds = (Instant.now().toEpochMilli() - instruction.getSignedAt()) / 1000;
            if (ageSeconds > props.getPacketMaxAgeSeconds()) {
                log.warn("Packet {}... too old ({}s), rejected",
                        packetHash.substring(0, 12), ageSeconds);
                return IngestResult.invalid(packetHash, "stale_packet");
            }
            if (ageSeconds < -300) {
                return IngestResult.invalid(packetHash, "future_dated");
            }

            Transaction tx = settlement.settle(instruction, packetHash, bridgeNodeId, hopCount);
            return IngestResult.settled(packetHash, tx);

        } catch (Exception e) {
            log.error("Ingestion error: {}", e.getMessage(), e);
            return IngestResult.invalid("?", "internal_error: " + e.getMessage());
        }
    }
}
