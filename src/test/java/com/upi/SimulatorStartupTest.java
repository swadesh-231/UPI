package com.upi;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.web.server.context.WebServerInitializedEvent;
import org.springframework.context.event.EventListener;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The first request can arrive as soon as the port is open, so the simulated phones must be ready before that. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "upi.operator.username=operator",
        "upi.operator.password=test-password",
        "upi.simulator.enabled=true",
        "upi.server-key.file=build/tmp/startup-test/server.key"})
class SimulatorStartupTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    /** Sends a payment at the moment the web server starts listening. */
    @TestConfiguration
    static class EarlyClient {

        private HttpResponse<String> response;

        @EventListener
        void portIsOpen(WebServerInitializedEvent event) throws Exception {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:"
                            + event.getWebServer().getPort() + "/api/v1/simulator/payments"))
                    .header("Content-Type", "application/json")
                    .header("Authorization",
                            "Basic " + Base64.getEncoder().encodeToString("operator:test-password".getBytes()))
                    .POST(HttpRequest.BodyPublishers.ofString("""
                            {"senderVpa": "alice@demo", "receiverVpa": "bob@demo", "amount": 1, "pin": "1234"}"""))
                    .build();
            response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    @Autowired
    private EarlyClient earlyClient;

    @Test
    void theFirstPossibleRequestFindsAllPhonesReady() {
        assertEquals(201, earlyClient.response.statusCode(), earlyClient.response.body());
    }
}
