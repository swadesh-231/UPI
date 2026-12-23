package com.upi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

import com.upi.dto.CreateAccountRequest;
import com.upi.entity.PaymentStatus;
import com.upi.entity.RejectionReason;
import com.upi.packet.DeviceKeys;
import com.upi.packet.PacketCrypto;
import com.upi.packet.PaymentInstruction;
import com.upi.packet.ServerKeys;
import com.upi.service.AccountService;
import com.upi.service.PacketService;
import com.upi.service.SettlementResult;
import com.upi.service.SettlementService;
import com.upi.service.VerifiedSender;
import java.math.BigDecimal;
import java.security.KeyPair;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The slow PIN check runs before the row locks, but what it found is only trusted if it is still true under them. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "upi.operator.password=test-password",
        "upi.server-key.file=build/tmp/pin-test/server.key"})
class PinCheckTest {

    private static final String PIN = "1234";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private AccountService accountService;
    @Autowired
    private PacketService packets;
    @Autowired
    private SettlementService settlement;
    @Autowired
    private ServerKeys serverKeys;
    @MockitoSpyBean
    private PasswordEncoder pinEncoder;

    private final KeyPair phone = DeviceKeys.generate();
    private String sender;
    private String receiver;

    @BeforeEach
    void openAccounts() {
        sender = openAccount();
        receiver = openAccount();
    }

    @Test
    void thePinIsCheckedWithoutHoldingATransaction() {
        List<Boolean> insideTransaction = new ArrayList<>();
        doAnswer(call -> {
            insideTransaction.add(TransactionSynchronizationManager.isActualTransactionActive());
            return call.callRealMethod();
        }).when(pinEncoder).matches(eq(PIN), any());

        assertEquals(PaymentStatus.SETTLED, packets.process(seal(payment(PIN)), "test", 0).status());

        assertEquals(List.of(false), insideTransaction);
    }

    @Test
    void aCheckAgainstAPinThatWasChangedIsNotTrusted() {
        String deviceKey = DeviceKeys.toBase64(phone.getPublic());
        String oldHash = pinEncoder.encode("9999");

        SettlementResult oldPin = settlement.settle(
                payment("9999"), new VerifiedSender(deviceKey, oldHash, true), "test", 0);
        SettlementResult newPin = settlement.settle(
                payment(PIN), new VerifiedSender(deviceKey, oldHash, false), "test", 0);

        assertEquals(RejectionReason.WRONG_PIN, oldPin.rejectionReason());
        assertEquals(PaymentStatus.SETTLED, newPin.status());
    }

    private String openAccount() {
        String vpa = "user-" + UUID.randomUUID() + "@test";
        accountService.create(new CreateAccountRequest(
                vpa, "Test", new BigDecimal("1000"), PIN, DeviceKeys.toBase64(phone.getPublic())));
        return vpa;
    }

    private PaymentInstruction payment(String pin) {
        return new PaymentInstruction(
                UUID.randomUUID(), sender, receiver, new BigDecimal("250"), pin, Instant.now());
    }

    private String seal(PaymentInstruction payment) {
        return Base64.getEncoder().encodeToString(
                PacketCrypto.seal(payment, phone.getPrivate(), serverKeys.publicKey()));
    }
}
