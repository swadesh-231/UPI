package com.upi.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** Uses the real application.yaml. */
class OperatorPasswordTest {

    @Configuration
    @EnableConfigurationProperties(UpiProperties.class)
    static class Settings {
    }

    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Settings.class);

    @Test
    void withoutAPasswordTheApplicationDoesNotStart() {
        application.run(context -> assertNotNull(context.getStartupFailure()));
    }

    @Test
    void thePasswordComesFromTheEnvironment() {
        application.withPropertyValues("UPI_OPERATOR_PASSWORD=secret").run(context -> {
            assertNull(context.getStartupFailure());
            assertEquals("secret", context.getBean(UpiProperties.class).operator().password());
        });
    }
}
