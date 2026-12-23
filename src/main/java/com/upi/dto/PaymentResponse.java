package com.upi.dto;

import com.upi.entity.Payment;
import com.upi.entity.enums.PaymentStatus;
import com.upi.entity.enums.RejectionReason;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID paymentId,
        String senderVpa,
        String receiverVpa,
        BigDecimal amount,
        PaymentStatus status,
        RejectionReason rejectionReason,
        Instant signedAt,
        Instant processedAt,
        String bridgeId,
        int hops) {

    public static PaymentResponse of(Payment payment) {
        return new PaymentResponse(payment.getPaymentId(), payment.getSenderVpa(), payment.getReceiverVpa(),
                payment.getAmount(), payment.getStatus(), payment.getRejectionReason(), payment.getSignedAt(),
                payment.getProcessedAt(), payment.getBridgeId(), payment.getHops());
    }
}
