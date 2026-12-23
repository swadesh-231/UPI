package com.upi;

import com.upi.packet.DeviceKeys;
import com.upi.packet.PacketCrypto;
import com.upi.packet.PaymentInstruction;
import com.upi.packet.ServerKeys;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyPair;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * How many payments per second can one busy merchant receive? Many senders pay the same receiver over HTTP.
 * Not part of the tests: run it with {@code ./gradlew benchmark}. Client, server and database share one computer,
 * so compare the numbers with each other and not with a production system.
 */
@Tag("benchmark")
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "upi.operator.username=operator",
        "upi.operator.password=test-password",
        "upi.server-key.file=build/tmp/benchmark/server.key",
        "logging.level.com.upi=warn"})
class ThroughputBenchmark {

    private static final int SENDERS = 64;
    private static final int CLIENTS = 32;
    private static final int PACKETS_PER_RUN = 4000;
    private static final int RUNS = 5;
    private static final long RUN_NANOS = 5_000_000_000L;
    private static final String MERCHANT = "merchant@bench";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @LocalServerPort
    private int port;
    @Autowired
    private ServerKeys serverKeys;

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Test
    void manySendersPayOneReceiver() throws Exception {
        openAccount(MERCHANT, DeviceKeys.generate());
        List<KeyPair> phones = new ArrayList<>();
        for (int i = 0; i < SENDERS; i++) {
            phones.add(DeviceKeys.generate());
            openAccount("sender-" + i + "@bench", phones.get(i));
        }

        run(phones); // warm-up, not counted
        double[] perSecond = new double[RUNS];
        for (int i = 0; i < RUNS; i++) {
            perSecond[i] = run(phones);
        }

        Arrays.sort(perSecond);
        System.out.printf("BENCHMARK %d senders, 1 receiver, %d clients: median %.1f payments/s (all runs: %s)%n",
                SENDERS, CLIENTS, perSecond[RUNS / 2], Arrays.toString(perSecond));
    }

    /** All packets are sealed before the clock starts, so only the server's work is measured. */
    private double run(List<KeyPair> phones) throws Exception {
        List<String> packets = new ArrayList<>();
        for (int i = 0; i < PACKETS_PER_RUN; i++) {
            int sender = i % SENDERS;
            packets.add(Base64.getEncoder().encodeToString(PacketCrypto.seal(
                    new PaymentInstruction(UUID.randomUUID(), "sender-" + sender + "@bench", MERCHANT,
                            new BigDecimal("0.01"), "1234", Instant.now()),
                    phones.get(sender).getPrivate(), serverKeys.publicKey())));
        }
        AtomicInteger next = new AtomicInteger();
        AtomicInteger settled = new AtomicInteger();
        long start = System.nanoTime();
        List<Future<?>> clients = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(CLIENTS)) {
            for (int c = 0; c < CLIENTS; c++) {
                clients.add(threads.submit(() -> {
                    int i;
                    while (System.nanoTime() - start < RUN_NANOS && (i = next.getAndIncrement()) < PACKETS_PER_RUN) {
                        upload(packets.get(i));
                        settled.incrementAndGet();
                    }
                    return null;
                }));
            }
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        for (Future<?> client : clients) {
            client.get(); // a failed upload fails the benchmark
        }
        return settled.get() / seconds;
    }

    private void upload(String packet) throws Exception {
        HttpResponse<String> response = post("/packets", """
                {"payload": "%s", "bridgeId": "bench", "hops": 1}""".formatted(packet));
        if (response.statusCode() != 200 || !response.body().contains("SETTLED")) {
            throw new IllegalStateException(response.statusCode() + " " + response.body());
        }
    }

    private void openAccount(String vpa, KeyPair phone) throws Exception {
        HttpResponse<String> response = post("/accounts", """
                {"vpa": "%s", "holderName": "Bench", "openingBalance": 100000, "pin": "1234", "devicePublicKey": "%s"}"""
                .formatted(vpa, DeviceKeys.toBase64(phone.getPublic())));
        if (response.statusCode() != 201) {
            throw new IllegalStateException(response.body());
        }
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (path.equals("/accounts")) { // uploads need no login, and its BCrypt check would distort the result
            request.header("Authorization",
                    "Basic " + Base64.getEncoder().encodeToString("operator:test-password".getBytes()));
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
