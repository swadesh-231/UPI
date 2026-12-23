package com.upi.packet;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.MGF1ParameterSpec;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;

/**
 * Seals a payment on the phone and opens it on the server: sign first, then encrypt.
 *
 * <p>The signature proves who sent the payment. Encryption alone cannot do that, because the server's public key
 * is public and anyone can encrypt with it.
 *
 * <pre>
 * packet    = header | iv (12) | AES-256-GCM( plaintext )
 * header    = version (1) | server key id (8) | RSA-OAEP( AES key ) (256 for RSA-2048)
 * plaintext = payment length (4) | payment | ECDSA P-256 signature
 * </pre>
 *
 * The header is authenticated as GCM additional data, so changing any byte of the packet makes it unreadable.
 */
public final class PacketCrypto {

    static final String SIGNATURE_ALGORITHM = "SHA256withECDSA";
    /** Signed with the payment, so this signature can never be reused for a different kind of message. */
    static final byte[] SIGNATURE_CONTEXT = "offline-payment/v1".getBytes(StandardCharsets.US_ASCII);

    private static final byte VERSION = 1;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int AES_KEY_BYTES = 32;
    private static final OAEPParameterSpec OAEP =
            new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);
    private static final SecureRandom RANDOM = new SecureRandom();

    private PacketCrypto() {
    }

    /** Runs on the sender's phone. */
    public static byte[] seal(PaymentInstruction instruction, PrivateKey deviceKey, RSAPublicKey serverKey) {
        return seal(instruction.toBytes(), deviceKey, serverKey);
    }

    /** Takes bytes, so tests can also seal a payment that {@link PaymentInstruction} would refuse. */
    static byte[] seal(byte[] payment, PrivateKey deviceKey, RSAPublicKey serverKey) {
        try {
            Signature signer = Signature.getInstance(SIGNATURE_ALGORITHM);
            signer.initSign(deviceKey);
            signer.update(SIGNATURE_CONTEXT);
            signer.update(payment);
            byte[] signature = signer.sign();
            byte[] plaintext = ByteBuffer.allocate(Integer.BYTES + payment.length + signature.length)
                    .putInt(payment.length).put(payment).put(signature).array();

            SecretKey aesKey = new SecretKeySpec(randomBytes(AES_KEY_BYTES), "AES");
            Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
            rsa.init(Cipher.ENCRYPT_MODE, serverKey, OAEP);
            byte[] wrappedKey = rsa.doFinal(aesKey.getEncoded());
            byte[] header = ByteBuffer.allocate(headerBytes(serverKey))
                    .put(VERSION).put(ServerKeys.keyId(serverKey)).put(wrappedKey).array();

            byte[] iv = randomBytes(IV_BYTES);
            byte[] ciphertext = aes(Cipher.ENCRYPT_MODE, aesKey, iv, header).doFinal(plaintext);
            return ByteBuffer.allocate(header.length + iv.length + ciphertext.length)
                    .put(header).put(iv).put(ciphertext).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not seal the payment", e);
        }
    }

    /**
     * Runs on the server. The caller must still check {@link SignedPayment#isSignedBy}.
     *
     * @throws PacketException if the packet was changed, cut short, or encrypted for another key
     */
    public static SignedPayment open(byte[] packet, ServerKeys serverKeys) {
        int headerBytes = headerBytes(serverKeys.publicKey());
        if (packet.length < headerBytes + IV_BYTES + TAG_BITS / 8 || packet[0] != VERSION) {
            throw PacketException.unreadable(null);
        }
        byte[] header = Arrays.copyOf(packet, headerBytes);
        byte[] keyId = Arrays.copyOfRange(header, 1, 1 + ServerKeys.KEY_ID_BYTES);
        if (!Arrays.equals(keyId, ServerKeys.keyId(serverKeys.publicKey()))) {
            throw PacketException.unknownServerKey();
        }
        try {
            Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
            rsa.init(Cipher.DECRYPT_MODE, serverKeys.privateKey(), OAEP);
            int wrappedKeyStart = 1 + ServerKeys.KEY_ID_BYTES;
            SecretKey aesKey = new SecretKeySpec(
                    rsa.doFinal(header, wrappedKeyStart, headerBytes - wrappedKeyStart), "AES");

            byte[] iv = Arrays.copyOfRange(packet, headerBytes, headerBytes + IV_BYTES);
            int bodyStart = headerBytes + IV_BYTES;
            ByteBuffer plaintext = ByteBuffer.wrap(aes(Cipher.DECRYPT_MODE, aesKey, iv, header)
                    .doFinal(packet, bodyStart, packet.length - bodyStart));

            int paymentLength = plaintext.getInt();
            if (paymentLength < 0 || paymentLength > plaintext.remaining()) {
                throw PacketException.unreadable(null);
            }
            byte[] payment = new byte[paymentLength];
            plaintext.get(payment);
            byte[] signature = new byte[plaintext.remaining()];
            plaintext.get(signature);
            return new SignedPayment(PaymentInstruction.fromBytes(payment), payment, signature);
        } catch (GeneralSecurityException | BufferUnderflowException | IllegalArgumentException e) {
            throw PacketException.unreadable(e);
        }
    }

    private static Cipher aes(int mode, SecretKey key, byte[] iv, byte[] header) throws GeneralSecurityException {
        Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(mode, key, new GCMParameterSpec(TAG_BITS, iv));
        aes.updateAAD(header);
        return aes;
    }

    private static int headerBytes(RSAPublicKey serverKey) {
        return 1 + ServerKeys.KEY_ID_BYTES + (serverKey.getModulus().bitLength() + 7) / 8;
    }

    private static byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
