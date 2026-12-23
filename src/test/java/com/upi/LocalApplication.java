package com.upi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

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
