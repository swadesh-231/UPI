package com.upi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.upi.dto.CreateAccountRequest;
import com.upi.packet.DeviceKeys;
import com.upi.packet.PacketCrypto;
import com.upi.packet.PaymentInstruction;
import com.upi.packet.ServerKeys;
import com.upi.service.AccountService;
import com.upi.service.PacketService;
import java.math.BigDecimal;
import java.security.KeyPair;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** That the ledger matches the balances after parallel payments is checked in OfflinePaymentIntegrationTest. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "upi.operator.password=test-password",
        "upi.server-key.file=build/tmp/ledger-test/server.key"})
class LedgerTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private AccountService accounts;
    @Autowired
    private PacketService packets;
    @Autowired
    private ServerKeys serverKeys;
    @Autowired
    private JdbcTemplate jdbc;

    private final KeyPair phone = DeviceKeys.generate();

    @Test
    void aPaymentWritesOneDebitAndOneCreditAndARejectedOneWritesNothing() {
        String sender = openAccount("100.00");
        String receiver = openAccount("0.00");

        pay(sender, receiver, "30.00");
        pay(sender, receiver, "70.01"); // too much

        assertEquals(List.of("OPENING 100.00", "DEBIT -30.00"), entriesOf(sender));
        assertEquals(List.of("OPENING 0.00", "CREDIT 30.00"), entriesOf(receiver));
    }

    @Test
    void ifTheLedgerCannotBeWrittenNothingElseIsWritten() {
        String sender = openAccount("100.00");
        String receiver = openAccount("0.00");
        // The debit is still accepted and only the last write, the credit, fails.
        jdbc.execute("alter table ledger_entries add constraint broken check (amount <> 13)");
        try {
            assertThrows(DataIntegrityViolationException.class, () -> pay(sender, receiver, "13.00"));
        } finally {
            jdbc.execute("alter table ledger_entries drop constraint broken");
        }

        assertEquals(new BigDecimal("100.00"), accounts.get(sender).getBalance());
        assertEquals(List.of("OPENING 100.00"), entriesOf(sender));
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from payments where sender_vpa = ?", Integer.class, sender));
    }

    @Test
    void entriesCannotBeChangedOrDeleted() {
        openAccount("100.00");
        for (String sql : List.of("update ledger_entries set amount = 1", "delete from ledger_entries",
                "truncate ledger_entries")) {
            DataAccessException e = assertThrows(DataAccessException.class, () -> jdbc.execute(sql), sql);
            assertTrue(e.getMessage().contains("append-only"), e.getMessage());
        }
    }

    private String openAccount(String balance) {
        String vpa = "user-" + UUID.randomUUID() + "@test";
        accounts.create(new CreateAccountRequest(
                vpa, "Test", new BigDecimal(balance), "1234", DeviceKeys.toBase64(phone.getPublic())));
        return vpa;
    }

    private void pay(String sender, String receiver, String amount) {
        byte[] sealed = PacketCrypto.seal(new PaymentInstruction(UUID.randomUUID(), sender, receiver,
                new BigDecimal(amount), "1234", Instant.now()), phone.getPrivate(), serverKeys.publicKey());
        packets.process(Base64.getEncoder().encodeToString(sealed), "test", 0);
    }

    private List<String> entriesOf(String vpa) {
        return jdbc.queryForList("select entry_type || ' ' || amount from ledger_entries where account_vpa = ? order by id",
                String.class, vpa);
    }
}
