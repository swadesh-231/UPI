package com.upi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jayway.jsonpath.JsonPath;
import com.upi.dto.CreateAccountRequest;
import com.upi.entity.Account;
import com.upi.entity.Payment;
import com.upi.packet.DeviceKeys;
import com.upi.packet.PacketCrypto;
import com.upi.packet.PaymentInstruction;
import com.upi.packet.RawPackets;
import com.upi.packet.ServerKeys;
import com.upi.repository.AccountRepository;
import com.upi.repository.PaymentRepository;
import com.upi.service.AccountService;
import com.upi.service.SettlementService;
import com.upi.service.VerifiedSender;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyPair;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Real HTTP requests against the whole application on a real PostgreSQL. Skipped on a computer without Docker;
 * GitHub Actions always runs it.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "upi.operator.username=operator",
        "upi.operator.password=test-password",
        "upi.simulator.enabled=true",
        "upi.server-key.file=build/tmp/integration-test/server.key"})
class OfflinePaymentIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    private static final String PIN = "1234";

    @LocalServerPort
    private int port;
    @Autowired
    private AccountService accountService;
    @Autowired
    private AccountRepository accounts;
    @Autowired
    private PaymentRepository payments;
    @Autowired
    private ServerKeys serverKeys;
    @Autowired
    private PasswordEncoder pinEncoder;
    @Autowired
    private DataSource dataSource;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TransactionTemplate transaction;
    @Autowired
    private SettlementService settlement;

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    private Customer sender;
    private Customer receiver;

    /** A customer with their phone's key. Every test gets new ones, so tests cannot affect each other. */
    private record Customer(String vpa, KeyPair phone) {
    }

    @BeforeEach
    void openAccounts() {
        sender = openAccount("1000.00");
        receiver = openAccount("1000.00");
    }

    /** After every test, so also after all the parallel ones. */
    @AfterEach
    void theLedgerExplainsEveryBalance() {
        assertEquals(List.of(), jdbc.queryForList("""
                select a.vpa, a.balance, sum(e.amount) as ledger
                from accounts a left join ledger_entries e on e.account_vpa = a.vpa
                group by a.vpa having a.balance is distinct from sum(e.amount)"""));
        assertEquals(List.of(), jdbc.queryForList("""
                select p.id, p.status, count(e.id) as entries, sum(e.amount) as total
                from payments p left join ledger_entries e on e.payment_id = p.id
                group by p.id
                having count(e.id) <> case p.status when 'SETTLED' then 2 else 0 end or sum(e.amount) <> 0"""));
    }

    // ------------------------------------------------------------------ settles exactly once

    @Test
    void twoHundredParallelUploadsOfOnePacketSettleOnce() throws Exception {
        String packet = seal(payment("250.00"), sender.phone());

        List<HttpResponse<String>> responses = inParallel(200, i -> upload(packet));

        assertTrue(responses.stream().allMatch(response -> response.statusCode() == 200));
        assertTrue(responses.stream().allMatch(response -> "SETTLED".equals(read(response, "$.status"))));
        assertEquals(199, responses.stream().filter(response -> read(response, "$.duplicate")).count());
        assertBalances("750.00", "1250.00");
        assertEquals(1, paymentsOf(sender).size());
    }

    @Test
    void encryptingTheSamePaymentAgainDoesNotPayTwice() throws Exception {
        PaymentInstruction payment = payment("250.00");

        inParallel(20, i -> upload(seal(payment, sender.phone())));

        assertBalances("750.00", "1250.00");
    }

    @Test
    void writingTheSameBytesInAnotherBase64FormDoesNotPayTwice() throws Exception {
        for (String amount : List.of("1.00", "10.00", "100.00")) { // three lengths, so padding is covered
            String packet = seal(payment(amount), sender.phone());
            for (String variant : base64Variants(packet)) {
                assertEquals(200, upload(variant).statusCode());
            }
        }
        assertBalances("889.00", "1111.00");
    }

    @Test
    void aPaymentIdUsedForAnotherPaymentIsRefused() throws Exception {
        PaymentInstruction first = payment("1.00");
        assertEquals(200, upload(seal(first, sender.phone())).statusCode());

        for (PaymentInstruction other : List.of(
                new PaymentInstruction(first.paymentId(), first.senderVpa(), first.receiverVpa(),
                        new BigDecimal("2.00"), PIN, first.signedAt()),
                new PaymentInstruction(first.paymentId(), first.senderVpa(), "someone@else",
                        first.amount(), PIN, first.signedAt()),
                new PaymentInstruction(first.paymentId(), first.senderVpa(), first.receiverVpa(),
                        first.amount(), PIN, first.signedAt().plusMillis(1)))) {
            assertProblem(409, "PAYMENT_ID_REUSED", upload(seal(other, sender.phone())));
        }
        assertBalances("999.00", "1001.00");
    }

    @Test
    void twoPaymentsWithOneIdAtTheSameMomentCannotBothSettle() throws Exception {
        UUID id = UUID.randomUUID();

        List<HttpResponse<String>> responses = inParallel(20, i -> upload(seal(new PaymentInstruction(id,
                sender.vpa(), receiver.vpa(), new BigDecimal(i + 1), PIN, Instant.now()), sender.phone())));

        assertEquals(1, responses.stream().filter(response -> response.statusCode() == 200).count());
        assertEquals(19, responses.stream().filter(response -> response.statusCode() == 409).count());
        assertEquals(1, paymentsOf(sender).size());
    }

    // ------------------------------------------------------------------ only the sender can pay

    @Test
    void aForgedPaymentIsRefusedAndNotRecorded() throws Exception {
        String forged = seal(payment("999.00"), DeviceKeys.generate());

        HttpResponse<String> response = upload(forged);

        assertEquals(403, response.statusCode());
        assertEquals("SENDER_NOT_VERIFIED", read(response, "$.code"));
        assertBalances("1000.00", "1000.00");
        assertEquals(0, paymentsOf(sender).size());
    }

    @Test
    void anUnknownSenderGetsTheSameAnswerAsABadSignature() throws Exception {
        PaymentInstruction payment = new PaymentInstruction(UUID.randomUUID(), "nobody@demo", receiver.vpa(),
                BigDecimal.ONE, PIN, Instant.now());

        HttpResponse<String> response = upload(seal(payment, sender.phone()));

        assertEquals(403, response.statusCode());
        assertEquals("SENDER_NOT_VERIFIED", read(response, "$.code"));
    }

    @Test
    void aWrongPinIsRejectedAndTheThirdOneLocksTheAccount() throws Exception {
        for (int i = 0; i < 3; i++) {
            upload(seal(payment("1.00", "9999", Instant.now()), sender.phone()));
        }
        upload(seal(payment("1.00"), sender.phone())); // correct PIN, but too late

        assertEquals(List.of("WRONG_PIN", "WRONG_PIN", "WRONG_PIN", "PIN_LOCKED"), rejectionsOf(sender));
        assertBalances("1000.00", "1000.00");
    }

    @Test
    void parallelWrongPinsAreCountedOneByOne() throws Exception {
        inParallel(20, i -> upload(seal(payment("1.00", "9999", Instant.now()), sender.phone())));

        List<String> rejections = rejectionsOf(sender);
        assertEquals(3, rejections.stream().filter("WRONG_PIN"::equals).count());
        assertEquals(17, rejections.stream().filter("PIN_LOCKED"::equals).count());
    }

    // ------------------------------------------------------------------ a replaced phone

    @Test
    void aLateCopyGetsItsResultAfterThePhoneWasReplaced() throws Exception {
        PaymentInstruction payment = payment("250.00");
        assertEquals(200, upload(seal(payment, sender.phone())).statusCode());
        replacePhone(sender);

        HttpResponse<String> late = upload(seal(payment, sender.phone()));

        assertEquals(200, late.statusCode(), late.body());
        assertEquals("SETTLED", read(late, "$.status"));
        assertTrue(JsonPath.<Boolean>read(late.body(), "$.duplicate"));
        assertBalances("750.00", "1250.00");
    }

    @Test
    void aReplacedPhoneCannotMakeANewPayment() throws Exception {
        assertEquals(200, upload(seal(payment("1.00"), sender.phone())).statusCode());
        replacePhone(sender);

        HttpResponse<String> response = upload(seal(payment("250.00"), sender.phone()));

        assertEquals(403, response.statusCode());
        assertEquals("SENDER_NOT_VERIFIED", read(response, "$.code"));
        assertBalances("999.00", "1001.00");
    }

    @Test
    void aPhoneReplacedWhileItsPaymentWaitsForTheLockCannotPay() throws Exception {
        String payment = seal(payment("250.00"), sender.phone());
        String newKey = DeviceKeys.toBase64(DeviceKeys.generate().getPublic());
        try (Connection replacement = dataSource.getConnection();
             ExecutorService thread = Executors.newSingleThreadExecutor()) {
            replacement.setAutoCommit(false);
            try (PreparedStatement update =
                         replacement.prepareStatement("update accounts set device_public_key = ? where vpa = ?")) {
                update.setString(1, newKey);
                update.setString(2, sender.vpa());
                update.executeUpdate();
            }
            Future<HttpResponse<String>> upload = thread.submit(() -> upload(payment)); // still sees the old key
            waitUntilAQueryIsBlocked();
            replacement.commit();

            assertEquals(403, upload.get().statusCode(), upload.get().body());
        }
        assertBalances("1000.00", "1000.00");
        assertEquals(0, paymentsOf(sender).size());
    }

    @Test
    void knowingAPaymentIdIsNotEnoughToSeeItsResult() throws Exception {
        PaymentInstruction payment = payment("250.00");
        assertEquals(200, upload(seal(payment, sender.phone())).statusCode());

        assertEquals(403, upload(seal(payment, DeviceKeys.generate())).statusCode());
    }

    @Test
    void replacingAPhoneDoesNotUndoABalanceChange() throws Exception {
        String newKey = DeviceKeys.toBase64(DeviceKeys.generate().getPublic());
        VerifiedSender verified = new VerifiedSender(DeviceKeys.toBase64(sender.phone().getPublic()),
                accounts.findPinHash(sender.vpa()).orElseThrow(), true);
        try (ExecutorService thread = Executors.newSingleThreadExecutor()) {
            Future<?> replacement = transaction.execute(status -> {
                settlement.settle(payment("100.00"), verified, "test-bridge", 0); // not committed yet
                Future<?> running = thread.submit(() -> accountService.createOrReplaceDevice(new CreateAccountRequest(
                        sender.vpa(), "Test", BigDecimal.ZERO, PIN, newKey)));
                waitUntilAQueryIsBlocked();
                return running;
            });
            replacement.get();
        }
        assertEquals(newKey, accounts.findDevicePublicKey(sender.vpa()).orElseThrow());
        assertBalances("900.00", "1100.00");
    }

    // ------------------------------------------------------------------ correct results

    @Test
    void aPaymentWithoutEnoughMoneyIsReportedAsRejected() throws Exception {
        String packet = seal(payment("1000.01"), sender.phone());

        HttpResponse<String> first = upload(packet);
        HttpResponse<String> second = upload(packet);

        assertEquals("REJECTED", read(first, "$.status"));
        assertEquals("REJECTED", read(second, "$.status"));
        assertTrue(JsonPath.<Boolean>read(second.body(), "$.duplicate"));
        assertFalse(first.body().contains("INSUFFICIENT_FUNDS"), "a stranger's phone must not learn the reason");
        assertEquals(List.of("INSUFFICIENT_FUNDS"), rejectionsOf(sender));
    }

    @Test
    void anOldPaymentIsRejected() throws Exception {
        Instant yesterday = Instant.now().minus(Duration.ofHours(25));

        upload(seal(payment("1.00", PIN, yesterday), sender.phone()));

        assertEquals(List.of("EXPIRED"), rejectionsOf(sender));
    }

    @Test
    void aSigningTimeThatCannotBeStoredGetsAFinalAnswer() {
        for (long signedAt : new long[] {Long.MIN_VALUE, Long.MAX_VALUE}) {
            HttpResponse<String> response = upload(
                    RawPackets.sealWithSignedAt(payment("1.00"), signedAt, sender.phone(), serverKeys));

            assertEquals(400, response.statusCode(), response.body());
            assertEquals("PACKET_UNREADABLE", read(response, "$.code"));
        }
    }

    @Test
    void aDamagedPacketIsABadRequest() throws Exception {
        HttpResponse<String> response = upload("AAAA");

        assertEquals(400, response.statusCode());
        assertEquals("PACKET_UNREADABLE", read(response, "$.code"));
    }

    // ------------------------------------------------------------------ nothing gets lost under load

    @Test
    void fiftyDifferentPaymentsFromOnePhoneAllSettle() throws Exception {
        inParallel(50, i -> upload(seal(payment("10.00"), sender.phone())));

        assertBalances("500.00", "1500.00");
        assertEquals(50, paymentsOf(sender).size());
    }

    @Test
    void twoPeoplePayingEachOtherAtOnceDoNotDeadlock() throws Exception {
        List<HttpResponse<String>> responses = inParallel(100, i -> {
            boolean forward = i % 2 == 0;
            Customer from = forward ? sender : receiver;
            Customer to = forward ? receiver : sender;
            return upload(seal(new PaymentInstruction(UUID.randomUUID(), from.vpa(), to.vpa(),
                    new BigDecimal("7.00"), PIN, Instant.now()), from.phone()));
        });

        assertTrue(responses.stream().allMatch(response -> "SETTLED".equals(read(response, "$.status"))));
        assertBalances("1000.00", "1000.00");
    }

    // ------------------------------------------------------------------ opening accounts

    @Test
    void ofManyParallelRequestsForOneVpaExactlyOneOpensTheAccount() throws Exception {
        String vpa = "user-" + UUID.randomUUID() + "@test";
        List<String> keys = IntStream.range(0, 10)
                .mapToObj(i -> DeviceKeys.toBase64(DeviceKeys.generate().getPublic())).toList();

        List<HttpResponse<String>> responses = inParallel(10, i -> openAccount(vpa, i, keys.get(i)));

        List<Integer> winners = IntStream.range(0, 10).filter(i -> responses.get(i).statusCode() == 201).boxed().toList();
        assertEquals(1, winners.size(), () -> responses.stream().map(HttpResponse::statusCode).toList().toString());
        for (int i = 0; i < 10; i++) {
            if (i != winners.getFirst()) {
                assertEquals(409, responses.get(i).statusCode());
                assertEquals("ACCOUNT_EXISTS", read(responses.get(i), "$.code"));
            }
        }
        int winner = winners.getFirst();
        Account account = accounts.findById(vpa).orElseThrow();
        assertEquals(keys.get(winner), accounts.findDevicePublicKey(vpa).orElseThrow());
        assertEquals(new BigDecimal(winner + ".00"), account.getBalance());
        assertTrue(pinEncoder.matches("100" + winner, account.getPinHash()));
    }

    @Test
    void openingAnExistingAccountChangesNothing() {
        HttpResponse<String> response = openAccount(
                sender.vpa(), 5, DeviceKeys.toBase64(DeviceKeys.generate().getPublic()));

        assertEquals(409, response.statusCode());
        assertBalances("1000.00", "1000.00");
        assertEquals(DeviceKeys.toBase64(sender.phone().getPublic()),
                accounts.findDevicePublicKey(sender.vpa()).orElseThrow());
    }

    // ------------------------------------------------------------------ every error has the same format

    @Test
    void aMissingOrWrongLoginIsAProblem() {
        String wrongLogin = "Basic " + Base64.getEncoder().encodeToString("operator:wrong".getBytes());
        for (HttpRequest.Builder request : List.of(
                request("/accounts"),
                request("/accounts").header("Authorization", wrongLogin),
                request("/accounts").header("X-Requested-With", "XMLHttpRequest"))) {
            HttpResponse<String> response = send(request.GET());
            assertProblem(401, "UNAUTHORIZED", response);
            assertEquals("/api/v1/accounts", read(response, "$.instance"));
            assertTrue(response.headers().firstValue("WWW-Authenticate").orElse("").startsWith("Basic"));
        }
    }

    @Test
    void errorsFromTheFrameworkAreProblemsToo() {
        assertProblem(404, "NOT_FOUND", send(asOperator("/nothing-here").GET()));
        assertProblem(405, "METHOD_NOT_ALLOWED", send(asOperator("/accounts").DELETE()));
        assertProblem(406, "NOT_ACCEPTABLE", send(request("/server-key").header("Accept", "text/csv").GET()));
        assertProblem(415, "UNSUPPORTED_MEDIA_TYPE", send(HttpRequest.newBuilder(request("/packets").build().uri())
                .header("Content-Type", "text/plain").POST(json("hello"))));
        assertProblem(400, "INVALID_REQUEST", send(request("/packets").POST(json("{\"payload\": "))));
        assertProblem(400, "INVALID_REQUEST", send(asOperator("/payments?page=abc").GET()));
        assertProblem(400, "INVALID_REQUEST", send(asOperator("//accounts").GET())); // refused before Spring MVC
        assertProblem(400, "INVALID_REQUEST", send(asOperator("/accounts;a=%25").GET()));

        HttpResponse<String> size = send(asOperator("/payments?size=0").GET());
        assertProblem(400, "INVALID_REQUEST", size);
        assertTrue(size.body().contains("\"size\""), size.body());
    }

    @Test
    void aPageBeyondTheLimitIsRefused() {
        assertProblem(400, "INVALID_REQUEST", send(asOperator("/payments?page=2147483647&size=100").GET()));
        assertEquals(200, send(asOperator("/payments?page=1000000&size=100").GET()).statusCode());
    }

    @Test
    void textThatTheDatabaseCannotStoreIsRefused() {
        assertProblem(400, "INVALID_REQUEST", send(asOperator("/payments?vpa=%00").GET()));
        for (String name : List.of("a\\u0000b", "a\\ud800b")) { // NUL and half of a surrogate pair
            assertProblem(400, "INVALID_REQUEST", openAccount("user-" + UUID.randomUUID() + "@test", name));
        }
        String emoji = "user-" + UUID.randomUUID() + "@test";
        assertEquals(201, openAccount(emoji, "Zoë 🙂").statusCode());
        assertEquals("Zoë 🙂", accounts.findById(emoji).orElseThrow().getHolderName());
    }

    // ------------------------------------------------------------------ the rest of the API

    @Test
    void balancesArePrivate() throws Exception {
        assertEquals(401, send(request("/accounts").GET()).statusCode());
        assertEquals(401, send(request("/payments").GET()).statusCode());
        assertEquals(401, send(request("/simulator/packets").DELETE()).statusCode());

        HttpResponse<String> asOperator = send(asOperator("/accounts/" + sender.vpa()).GET());
        assertEquals(200, asOperator.statusCode());
        assertFalse(asOperator.body().contains("pin"));
    }

    @Test
    void invalidRequestsNameTheField() throws Exception {
        HttpResponse<String> response = send(asOperator("/simulator/payments").POST(json("""
                {"senderVpa": "alice@demo", "receiverVpa": "bob@demo", "amount": 0.015, "pin": "1234"}""")));

        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("\"amount\""), response.body());
    }

    @Test
    void inTheSimulatorThreeBridgesUploadAndOnePaymentSettles() throws Exception {
        HttpResponse<String> sent = send(asOperator("/simulator/payments").POST(json("""
                {"senderVpa": "alice@demo", "receiverVpa": "bob@demo", "amount": 250, "pin": "1234"}""")));
        assertEquals(201, sent.statusCode());
        for (int round = 0; round < 3; round++) {
            assertEquals(200, send(asOperator("/simulator/rounds").POST(json(""))).statusCode());
        }

        HttpResponse<String> uploads = send(asOperator("/simulator/uploads").POST(json("")));

        assertEquals(3, JsonPath.<Integer>read(uploads.body(), "$.uploads"));
        assertEquals(1, JsonPath.<Integer>read(uploads.body(), "$.settled"));
        assertEquals(2, JsonPath.<Integer>read(uploads.body(), "$.duplicates"));
    }

    @Test
    void theDemoPageIsPublicButItsDataIsNot() {
        String root = "http://localhost:" + port;
        for (String file : List.of("/", "/demo.css", "/demo.js")) {
            assertEquals(200, send(HttpRequest.newBuilder(URI.create(root + file)).GET()).statusCode(), file);
        }
        assertEquals(401, send(request("/simulator/phones").GET()).statusCode());
        assertEquals(401, send(request("/accounts").GET()).statusCode());
    }

    @Test
    void swaggerIsPublic() throws Exception {
        String root = "http://localhost:" + port;
        HttpResponse<String> docs = send(HttpRequest.newBuilder(URI.create(root + "/v3/api-docs")).GET());
        assertEquals(200, docs.statusCode());
        assertFalse(docs.body().contains("\"/error\""), "the internal error page is not part of the API");
        assertEquals(200, send(HttpRequest.newBuilder(URI.create(root + "/actuator/health")).GET()).statusCode());
    }

    // ------------------------------------------------------------------ helpers

    private Customer openAccount(String balance) {
        KeyPair phone = DeviceKeys.generate();
        String vpa = "user-" + UUID.randomUUID() + "@test";
        accountService.create(new CreateAccountRequest(
                vpa, "Test", new BigDecimal(balance), PIN, DeviceKeys.toBase64(phone.getPublic())));
        return new Customer(vpa, phone);
    }

    /** Over HTTP. The number makes each request different: PIN, opening balance and name. */
    private HttpResponse<String> openAccount(String vpa, int number, String deviceKey) {
        return send(asOperator("/accounts").POST(json("""
                {"vpa": "%s", "holderName": "Request %d", "openingBalance": %d, "pin": "100%d", "devicePublicKey": "%s"}"""
                .formatted(vpa, number, number, number, deviceKey))));
    }

    private HttpResponse<String> openAccount(String vpa, String holderName) {
        return send(asOperator("/accounts").POST(json("""
                {"vpa": "%s", "holderName": "%s", "openingBalance": 0, "pin": "1234", "devicePublicKey": "%s"}"""
                .formatted(vpa, holderName, DeviceKeys.toBase64(DeviceKeys.generate().getPublic())))));
    }

    /** The customer registers a new phone, so the key in {@link Customer#phone()} is the old one. */
    private void replacePhone(Customer customer) {
        accountService.createOrReplaceDevice(new CreateAccountRequest(customer.vpa(), "Test", BigDecimal.ZERO, PIN,
                DeviceKeys.toBase64(DeviceKeys.generate().getPublic())));
    }

    private void waitUntilAQueryIsBlocked() {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            for (int i = 0; i < 200; i++) {
                try (ResultSet blocked = statement.executeQuery(
                        "select count(*) from pg_stat_activity where wait_event_type = 'Lock'")) {
                    blocked.next();
                    if (blocked.getInt(1) > 0) {
                        return;
                    }
                }
                Thread.sleep(50);
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        throw new AssertionError("No query was blocked within 10 seconds");
    }

    private static void assertProblem(int status, String code, HttpResponse<String> response) {
        assertEquals(status, response.statusCode(), response.body());
        assertEquals("application/problem+json", response.headers().firstValue("Content-Type").orElse(""));
        assertEquals(code, read(response, "$.code"));
        assertEquals(status, JsonPath.<Integer>read(response.body(), "$.status"));
    }

    private PaymentInstruction payment(String amount) {
        return payment(amount, PIN, Instant.now());
    }

    private PaymentInstruction payment(String amount, String pin, Instant signedAt) {
        return new PaymentInstruction(
                UUID.randomUUID(), sender.vpa(), receiver.vpa(), new BigDecimal(amount), pin, signedAt);
    }

    private String seal(PaymentInstruction payment, KeyPair phone) {
        return Base64.getEncoder().encodeToString(
                PacketCrypto.seal(payment, phone.getPrivate(), serverKeys.publicKey()));
    }

    private HttpResponse<String> upload(String payload) {
        return send(request("/packets").POST(json("""
                {"payload": "%s", "bridgeId": "test-bridge", "hops": 2}""".formatted(payload))));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .header("Content-Type", "application/json");
    }

    private HttpRequest.Builder asOperator(String path) {
        return request(path).header("Authorization",
                "Basic " + Base64.getEncoder().encodeToString("operator:test-password".getBytes()));
    }

    private static HttpRequest.BodyPublisher json(String body) {
        return HttpRequest.BodyPublishers.ofString(body);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) {
        try {
            return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static <T> T read(HttpResponse<String> response, String path) {
        return JsonPath.read(response.body(), path);
    }

    private void assertBalances(String expectedSender, String expectedReceiver) {
        assertEquals(new BigDecimal(expectedSender), accounts.findById(sender.vpa()).orElseThrow().getBalance());
        assertEquals(new BigDecimal(expectedReceiver), accounts.findById(receiver.vpa()).orElseThrow().getBalance());
    }

    private List<Payment> paymentsOf(Customer customer) {
        return payments.findAll().stream()
                .filter(payment -> payment.getSenderVpa().equals(customer.vpa())).toList();
    }

    private List<String> rejectionsOf(Customer customer) {
        return paymentsOf(customer).stream().map(payment -> payment.getRejectionReason().name()).toList();
    }

    /** Runs the action n times on separate threads that all start together. */
    private static <T> List<T> inParallel(int n, IntFunction<T> action) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> running = new ArrayList<>();
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < n; i++) {
                int index = i;
                running.add(threads.submit(() -> {
                    start.await();
                    return action.apply(index);
                }));
            }
            start.countDown();
        }
        List<T> results = new ArrayList<>();
        for (Future<T> future : running) {
            results.add(future.get());
        }
        return results;
    }

    /** Every text that Java's Base64 decoder turns into the same bytes: padding and unused last bits can differ. */
    private static Set<String> base64Variants(String base64) {
        byte[] bytes = Base64.getDecoder().decode(base64);
        String withoutPadding = base64.replace("=", "");
        String start = withoutPadding.substring(0, withoutPadding.length() - 1);
        Set<String> variants = new LinkedHashSet<>(List.of(base64));
        for (char last : "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray()) {
            for (String padding : List.of("", "=", "==")) {
                String candidate = start + last + padding;
                try {
                    if (Arrays.equals(bytes, Base64.getDecoder().decode(candidate))) {
                        variants.add(candidate);
                    }
                } catch (IllegalArgumentException e) {
                    // Not valid base64 at all.
                }
            }
        }
        return variants;
    }
}
