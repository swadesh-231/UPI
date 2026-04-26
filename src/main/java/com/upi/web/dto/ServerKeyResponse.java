package com.upi.web.dto;

public record ServerKeyResponse(
        String publicKey,
        String algorithm,
        String hybridScheme
) {}
