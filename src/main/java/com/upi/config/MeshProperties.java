package com.upi.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "upi.mesh")
@Getter
@Setter
public class MeshProperties {

    private long idempotencyTtlSeconds = 86_400;
    private long packetMaxAgeSeconds = 86_400;
    private int defaultTtl = 5;
    private String defaultStartDevice = "phone-alice";
}
