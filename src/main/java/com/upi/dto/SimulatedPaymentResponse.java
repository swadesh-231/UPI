package com.upi.dto;

import java.util.UUID;

public record SimulatedPaymentResponse(UUID paymentId, UUID packetId, String phone, int packetBytes) {
}
