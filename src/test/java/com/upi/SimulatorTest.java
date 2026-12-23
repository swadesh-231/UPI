package com.upi;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.upi.dto.CreateAccountRequest;
import com.upi.dto.SimulatedPaymentRequest;
import com.upi.dto.SimulatedUploadsResponse;
import com.upi.packet.DeviceKeys;
import com.upi.service.AccountService;
import com.upi.service.SimulatorService;
import java.math.BigDecimal;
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

/** The simulator on its own server, because these tests change the demo accounts. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "upi.operator.username=operator",
        "upi.operator.password=test-password",
        "upi.simulator.enabled=true",
        "upi.server-key.file=build/tmp/simulator-test/server.key"})
class SimulatorTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    /** Sends a payment as soon as the port is open. The simulated phones must be ready before that. */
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
    private SimulatorService simulator;
    @Autowired
    private AccountService accounts;
    @Autowired
    private EarlyClient earlyClient;

    @Test
    void theFirstPossibleRequestFindsAllPhonesReady() {
        assertEquals(201, earlyClient.response.statusCode(), earlyClient.response.body());
    }

    @Test
    void oneRefusedUploadDoesNotHideTheOtherResults() {
        simulator.clearPhones();
        simulator.pay(new SimulatedPaymentRequest("bob@demo", "alice@demo", BigDecimal.ONE, "1234"));
        simulator.pay(new SimulatedPaymentRequest("carol@demo", "alice@demo", BigDecimal.ONE, "1234"));
        accounts.createOrReplaceDevice(new CreateAccountRequest("carol@demo", "Carol", BigDecimal.ZERO, "1234",
                DeviceKeys.toBase64(DeviceKeys.generate().getPublic()))); // so the server refuses Carol's payment
        for (int round = 0; round < 5; round++) {
            simulator.gossip();
        }

        SimulatedUploadsResponse response = simulator.upload();

        assertEquals(6, response.uploads());
        assertEquals(1, response.settled());
        assertEquals(2, response.duplicates());
        assertEquals(3, response.failed());
        assertEquals(3, response.results().stream()
                .filter(result -> "SENDER_NOT_VERIFIED".equals(result.error())).count());
        assertEquals(0, simulator.upload().uploads(), "a refusal is final, so the bridges delete the packet");
    }
}
