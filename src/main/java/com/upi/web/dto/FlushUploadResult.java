package com.upi.web.dto;

public record FlushUploadResult(
        String bridgeNode,
        String packetId,
        String outcome,
        String reason,
        long transactionId
) {}
