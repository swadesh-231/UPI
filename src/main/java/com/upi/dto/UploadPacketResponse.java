package com.upi.dto;

import com.upi.entity.enums.PaymentStatus;
import com.upi.service.SettlementResult;
import java.util.UUID;

public record UploadPacketResponse(UUID paymentId, PaymentStatus status, boolean duplicate) {

    public static UploadPacketResponse of(SettlementResult result) {
        return new UploadPacketResponse(result.paymentId(), result.status(), result.duplicate());
    }
}
