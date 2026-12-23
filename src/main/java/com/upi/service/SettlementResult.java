package com.upi.service;

import com.upi.entity.Payment;
import com.upi.entity.enums.PaymentStatus;
import com.upi.entity.enums.RejectionReason;
import com.upi.exception.ApiException;
import com.upi.packet.PaymentInstruction;
import java.util.UUID;

public record SettlementResult(
        UUID paymentId, PaymentStatus status, RejectionReason rejectionReason, boolean duplicate) {

    static SettlementResult ofCopy(PaymentInstruction instruction, Payment earlier) {
        if (!earlier.isResultOf(instruction)) {
            throw ApiException.paymentIdReused();
        }
        return of(earlier, true);
    }

    static SettlementResult ofFirst(Payment payment) {
        return of(payment, false);
    }

    private static SettlementResult of(Payment payment, boolean duplicate) {
        return new SettlementResult(
                payment.getPaymentId(), payment.getStatus(), payment.getRejectionReason(), duplicate);
    }
}
