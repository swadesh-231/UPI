package com.upi.dto;

import com.upi.packet.PaymentInstruction;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateAccountRequest(
        @NotNull @Pattern(regexp = PaymentInstruction.VPA_REGEX, message = "must look like name@bank") String vpa,
        @NotBlank @Size(max = 100)
        @Pattern(regexp = "[^\\p{Cntrl}\\p{Cs}]*", message = "must not contain control characters")
        String holderName,
        @NotNull @PositiveOrZero @Digits(integer = 9, fraction = 2) BigDecimal openingBalance,
        @NotNull @Pattern(regexp = PaymentInstruction.PIN_REGEX, message = "must be 4 or 6 digits") String pin,
        @NotBlank @Size(max = 500) String devicePublicKey) {

    @Override
    public String toString() {
        return "CreateAccountRequest[vpa=" + vpa + "]";
    }
}
