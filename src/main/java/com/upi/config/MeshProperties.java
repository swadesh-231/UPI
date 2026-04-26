package com.upi.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Type-safe binding for the {@code upi.mesh.*} block in application.yaml.
 * Centralises tunables so services don't sprinkle @Value everywhere.
 * Registered via {@link AppConfig}'s @EnableConfigurationProperties.
 */
@ConfigurationProperties(prefix = "upi.mesh")
@Getter
@Setter
public class MeshProperties {

    /** Idempotency cache entry lifetime. */
    private long idempotencyTtlSeconds = 86_400;

    /** Maximum age (signedAt vs now) for an inbound packet. */
    private long packetMaxAgeSeconds = 86_400;

    /** Default TTL (hops) when injecting a packet from the demo endpoint. */
    private int defaultTtl = 5;

    /** Default device used as the sender's mesh entry-point in the demo. */
    private String defaultStartDevice = "phone-alice";
}
