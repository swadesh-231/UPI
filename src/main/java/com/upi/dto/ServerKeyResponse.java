package com.upi.dto;

public record ServerKeyResponse(
        String publicKey,
        String algorithm,
        String hybridScheme
) {}
