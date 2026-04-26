package com.upi.service;

import java.security.PrivateKey;
import java.security.PublicKey;

/** Holds the server's RSA keypair used for hybrid encryption. */
public interface ServerKeyService {

    PublicKey getPublicKey();

    PrivateKey getPrivateKey();

    String getPublicKeyBase64();
}
