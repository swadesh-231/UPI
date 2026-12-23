package com.upi.service;

import com.upi.entity.Payment;
import com.upi.entity.PaymentStatus;
import com.upi.entity.RejectionReason;
import java.util.UUID;

/** @param duplicate true if this payment already had its result before this upload */
public record SettlementResult(
        UUID paymentId, PaymentStatus status, RejectionReason rejectionReason, boolean duplicate) {

    static SettlementResult of(Payment payment, boolean duplicate) {
        return new SettlementResult(
                payment.getPaymentId(), payment.getStatus(), payment.getRejectionReason(), duplicate);
    }
}
