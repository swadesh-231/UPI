package com.upi.dto;

import com.upi.packet.PaymentInstruction;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** @param devicePublicKey the phone's P-256 public key: base64 of the X.509 (SPKI) encoding */
public record CreateAccountRequest(
        @NotNull @Pattern(regexp = PaymentInstruction.VPA_REGEX, message = "must look like name@bank") String vpa,
        @NotBlank @Size(max = 100) String holderName,
        @NotNull @PositiveOrZero @Digits(integer = 9, fraction = 2) BigDecimal openingBalance,
        @NotNull @Pattern(regexp = PaymentInstruction.PIN_REGEX, message = "must be 4 or 6 digits") String pin,
        @NotBlank @Size(max = 500) String devicePublicKey) {

    /** Leaves the PIN out of logs. */
    @Override
    public String toString() {
        return "CreateAccountRequest[vpa=" + vpa + "]";
    }
}
