package com.upi.entity;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Over-the-wire packet that hops phone-to-phone over the simulated mesh.
 *
 * Outer fields (packetId, ttl, createdAt) are visible to intermediates for
 * routing/dedup. The {@code ciphertext} is opaque — encrypted with the
 * server's public key so only the server can read it.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MeshPacket {

    @NotBlank
    private String packetId;

    @Min(0)
    private int ttl;

    @NotNull
    private Long createdAt;

    @NotBlank
    private String ciphertext;
}
