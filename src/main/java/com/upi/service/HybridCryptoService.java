package com.upi.service;

import com.upi.entity.PaymentInstruction;

import java.security.PublicKey;

/**
 * Hybrid encryption (RSA-OAEP wraps an AES-256-GCM session key).
 *
 * Wire format (after base64 decoding):
 *   [ 256B RSA-OAEP-encrypted AES key ][ 12B GCM IV ][ AES-GCM ciphertext + 16B tag ]
 */
public interface HybridCryptoService {

    String encrypt(PaymentInstruction instruction, PublicKey serverPublicKey) throws Exception;

    PaymentInstruction decrypt(String base64Ciphertext) throws Exception;

    /** SHA-256 hex of the ciphertext — the canonical idempotency key. */
    String hashCiphertext(String base64Ciphertext) throws Exception;
}
