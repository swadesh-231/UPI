package com.upi.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("upi")
public record UpiProperties(
        @NotNull @Valid ServerKey serverKey,
        @NotNull @Valid Operator operator,
        @NotNull @Valid Settlement settlement,
        @NotNull @Valid Simulator simulator) {

    public record ServerKey(@NotNull Path file, String base64) {
    }

    public record Operator(@NotBlank String username, @NotBlank String password) {
    }

    public record Settlement(
            @NotNull Duration maxPacketAge,
            @NotNull Duration maxClockAhead,
            @Min(1) int maxWrongPins,
            @NotNull Duration pinLock) {
    }

    public record Simulator(
            boolean enabled,
            @Min(1) int packetTtl,
            double lossRate) {
    }
}
