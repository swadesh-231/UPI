package com.upi.dto;

import com.upi.entity.enums.PaymentStatus;
import com.upi.entity.enums.RejectionReason;
import java.util.List;
import java.util.UUID;

public record SimulatedUploadsResponse(
        int uploads, long settled, long duplicates, long failed, List<Result> results) {

    public record Result(String bridge, int hops, UUID paymentId, PaymentStatus status,
                         RejectionReason rejectionReason, boolean duplicate, String error) {
    }
}
