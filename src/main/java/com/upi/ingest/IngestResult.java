package com.upi.ingest;

import com.upi.ledger.Transaction;

/**
 * Outcome of {@link BridgeIngestionService#ingest}.
 *
 * - SETTLED          — packet decrypted, fresh, debit/credit committed
 * - DUPLICATE_DROPPED— ciphertext-hash already seen (idempotency win)
 * - INVALID          — decryption failed, stale, or other rejection (see {@link #reason()})
 */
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
