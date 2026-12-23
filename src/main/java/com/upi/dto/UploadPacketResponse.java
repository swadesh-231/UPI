package com.upi.dto;

import com.upi.entity.PaymentStatus;
import com.upi.service.SettlementResult;
import java.util.UUID;

/**
 * What the bridge learns. The bridge is a stranger's phone, so it gets no amount, no names and no rejection reason:
 * "wrong PIN" or "too little money" is private to the sender. A 200 means the result is final and the bridge can
 * delete the packet.
 */
public record UploadPacketResponse(UUID paymentId, PaymentStatus status, boolean duplicate) {

    public static UploadPacketResponse of(SettlementResult result) {
        return new UploadPacketResponse(result.paymentId(), result.status(), result.duplicate());
    }
}
