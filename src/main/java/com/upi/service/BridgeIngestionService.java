package com.upi.service;

import com.upi.config.MeshProperties;
import com.upi.crypto.HybridCryptoService;
import com.upi.model.MeshPacket;
import com.upi.model.PaymentInstruction;
import com.upi.model.Transaction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Orchestrates the full server-side pipeline for one inbound packet from a
 * bridge node:
 *   1. Hash the ciphertext.
 *   2. Try to claim that hash via the idempotency cache. Duplicate? Drop.
 *   3. Decrypt with the server's private key. Tampered? Reject.
 *   4. Freshness check (signedAt vs now).
 *   5. Hand off to SettlementService for the actual debit/credit.
 *
 * Acts as a Facade over crypto + idempotency + settlement.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BridgeIngestionService {

    private final HybridCryptoService crypto;
    private final IdempotencyService idempotency;
    private final SettlementService settlement;
    private final MeshProperties props;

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

    public record IngestResult(String outcome, String packetHash, String reason, Long transactionId) {
        public static IngestResult settled(String hash, Transaction tx) {
            return new IngestResult("SETTLED", hash, null, tx.getId());
        }
        public static IngestResult duplicate(String hash) {
            return new IngestResult("DUPLICATE_DROPPED", hash, null, null);
        }
        public static IngestResult invalid(String hash, String reason) {
            return new IngestResult("INVALID", hash, reason, null);
        }
    }
}
