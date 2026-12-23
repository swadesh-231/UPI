package com.upi.dto;

import com.upi.packet.PaymentInstruction;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record SimulatedPaymentRequest(
        @Schema(example = "alice@demo")
        @NotNull @Pattern(regexp = PaymentInstruction.VPA_REGEX, message = "must look like name@bank")
        String senderVpa,
        @Schema(example = "bob@demo")
        @NotNull @Pattern(regexp = PaymentInstruction.VPA_REGEX, message = "must look like name@bank")
        String receiverVpa,
        @Schema(example = "250.00") @NotNull @Positive @Digits(integer = 9, fraction = 2)
        BigDecimal amount,
        @Schema(example = "1234")
        @NotNull @Pattern(regexp = PaymentInstruction.PIN_REGEX, message = "must be 4 or 6 digits")
        String pin) {

    /** Leaves the PIN out of logs. */
    @Override
    public String toString() {
        return "SimulatedPaymentRequest[%s -> %s, %s]".formatted(senderVpa, receiverVpa, amount);
    }
}
