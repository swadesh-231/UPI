package com.upi.crypto;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Base64;

/**
 * Holds the server's RSA keypair.
 *
 * In production, the private key would live in an HSM or a KMS — never in the
 * JAR. For the demo we generate a fresh keypair every boot. The public key is
 * exposed via /api/server-key so simulated sender devices can encrypt.
 */
@Component
@Slf4j
public class ServerKeyHolder {

    @Getter
    private PublicKey publicKey;
    @Getter
    private PrivateKey privateKey;

    @PostConstruct
    public void init() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair keyPair = gen.generateKeyPair();
        this.publicKey = keyPair.getPublic();
        this.privateKey = keyPair.getPrivate();
        log.info("Server RSA keypair generated (2048-bit). Public key fingerprint: {}...",
                getPublicKeyBase64().substring(0, 32));
    }

    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }
}
