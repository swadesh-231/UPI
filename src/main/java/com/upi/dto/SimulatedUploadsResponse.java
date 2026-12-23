package com.upi.dto;

import com.upi.entity.PaymentStatus;
import com.upi.entity.RejectionReason;
import java.util.List;
import java.util.UUID;

/**
 * The simulator belongs to the operator, so unlike a real bridge it may show the rejection reason.
 *
 * @param failed uploads without a result; {@link Result#error} has the code that the bridge got instead
 */
public record SimulatedUploadsResponse(
        int uploads, long settled, long duplicates, long failed, List<Result> results) {

    public record Result(String bridge, int hops, UUID paymentId, PaymentStatus status,
                         RejectionReason rejectionReason, boolean duplicate, String error) {
    }
}
