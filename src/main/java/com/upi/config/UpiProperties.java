package com.upi.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** All settings under {@code upi.*}. The application does not start if one is missing or out of range. */
@Validated
@ConfigurationProperties("upi")
public record UpiProperties(
        @NotNull @Valid ServerKey serverKey,
        @NotNull @Valid Operator operator,
        @NotNull @Valid Settlement settlement,
        @NotNull @Valid Simulator simulator) {

    /**
     * @param file   where the RSA key is kept; created on the first start
     * @param base64 optional PKCS#8 key that is used instead of the file
     */
    public record ServerKey(@NotNull Path file, String base64) {
    }

    public record Operator(@NotBlank String username, @NotBlank String password) {
    }

    /**
     * @param maxPacketAge  how long a payment may travel before it expires
     * @param maxClockAhead how far a phone's clock may run ahead of the server
     * @param maxWrongPins  wrong PINs in a row before the account is locked
     * @param pinLock       how long that lock lasts
     */
    public record Settlement(
            @NotNull Duration maxPacketAge,
            @NotNull Duration maxClockAhead,
            @Min(1) int maxWrongPins,
            @NotNull Duration pinLock) {
    }

    /** @param lossRate chance from 0 to 1 that one phone-to-phone transfer fails */
    public record Simulator(
            boolean enabled,
            @Min(1) int packetTtl,
            double lossRate) {
    }
}
