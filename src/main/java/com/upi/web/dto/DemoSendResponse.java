package com.upi.web.dto;

public record DemoSendResponse(
        String packetId,
        String ciphertextPreview,
        int ttl,
        String injectedAt
) {}
