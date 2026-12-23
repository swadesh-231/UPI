package com.upi.dto;

/** @param publicKey base64 of the X.509 (SPKI) encoding */
public record ServerKeyResponse(String keyId, String publicKey, String algorithm) {
}
