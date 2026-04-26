package com.upi.service.impl;

import com.upi.service.ServerKeyService;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Base64;

/**
 * Generates a fresh RSA-2048 keypair on every startup.
 * In production, the private key would live in an HSM or KMS.
 */
@Service
@Slf4j
public class ServerKeyServiceImpl implements ServerKeyService {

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

    @Override
    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }
}
