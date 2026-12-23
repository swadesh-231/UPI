package com.upi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Starts the application from the IDE with one click, or with {@code ./gradlew bootTestRun}. Needs only Docker: it
 * brings its own empty PostgreSQL, the demo login (operator / demo-password) and the simulator. It is test code, so
 * none of this is in the real application, which still refuses to start without an operator password.
 */
public class LocalApplication {

    public static void main(String[] args) {
        SpringApplication.from(UpiApplication::main).with(Database.class).run(
                "--upi.operator.password=demo-password",
                "--upi.simulator.enabled=true",
                "--upi.server-key.file=build/tmp/local/server.key");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Database {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:17-alpine");
        }
    }
}
