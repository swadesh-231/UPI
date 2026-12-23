package com.upi.config;

import com.upi.packet.ServerKeys;
import java.io.IOException;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AppConfig {

    /** Injected instead of calling Instant.now(), so tests can move time. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    ServerKeys serverKeys(UpiProperties properties) throws IOException {
        UpiProperties.ServerKey key = properties.serverKey();
        if (key.base64() != null && !key.base64().isBlank()) {
            return ServerKeys.fromBase64(key.base64());
        }
        return ServerKeys.loadOrCreate(key.file());
    }
}
