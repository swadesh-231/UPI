package com.upi.dto;

import com.upi.entity.PaymentStatus;
import com.upi.entity.RejectionReason;
import java.util.List;
import java.util.UUID;

/** The simulator belongs to the operator, so unlike a real bridge it may show the rejection reason. */
public record SimulatedUploadsResponse(int uploads, long settled, long duplicates, List<Result> results) {

    public record Result(String bridge, int hops, UUID paymentId, PaymentStatus status,
                         RejectionReason rejectionReason, boolean duplicate) {
    }
}
