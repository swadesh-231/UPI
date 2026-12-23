package com.upi.packet;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * The signing key of one phone: ECDSA on curve P-256, which Android can keep inside its secure hardware.
 * The private key stays on the phone. The server stores only the public key, from account registration.
 */
public final class DeviceKeys {

    private DeviceKeys() {
    }

    public static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("This JVM does not support P-256", e);
        }
    }

    public static String toBase64(PublicKey key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }

    /** @throws IllegalArgumentException if the text is not a P-256 public key */
    public static PublicKey fromBase64(String text) {
        try {
            byte[] der = Base64.getDecoder().decode(text);
            PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(der));
            if (((ECPublicKey) key).getParams().getCurve().getField().getFieldSize() != 256) {
                throw new IllegalArgumentException("The key must use curve P-256");
            }
            return key;
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Not a valid P-256 public key", e);
        }
    }
}
