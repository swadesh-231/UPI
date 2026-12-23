package com.upi.service;

import com.upi.entity.Payment;
import com.upi.entity.PaymentStatus;
import com.upi.entity.RejectionReason;
import com.upi.exception.ApiException;
import com.upi.packet.PaymentInstruction;
import java.util.UUID;

/** @param duplicate true if this payment already had its result before this upload */
public record SettlementResult(
        UUID paymentId, PaymentStatus status, RejectionReason rejectionReason, boolean duplicate) {

    /** The answer for a copy. A different payment with the same id must not be told that it settled. */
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
