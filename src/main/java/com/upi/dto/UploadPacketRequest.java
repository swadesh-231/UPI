package com.upi.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * @param payload  the sealed packet, base64
 * @param bridgeId name the uploading phone gives itself; stored for information only
 * @param hops     how many phones the packet passed; stored for information only
 */
public record UploadPacketRequest(
        @NotBlank @Size(max = 4096) String payload,
        @NotNull @Pattern(regexp = "[A-Za-z0-9._-]{1,64}") String bridgeId,
        @Min(0) @Max(1000) int hops) {
}
