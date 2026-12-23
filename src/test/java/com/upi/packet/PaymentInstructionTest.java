package com.upi.packet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentInstructionTest {

    @Test
    void rejectsAmountsThatWouldNeedRounding() {
        for (String amount : List.of("0.015", "0.005", "10.001")) {
            assertThrows(IllegalArgumentException.class, () -> payment("bob@demo", amount, "1234"), amount);
        }
    }

    @Test
    void rejectsAmountsThatAreNotPositiveOrTooLarge() {
        for (String amount : List.of("0", "0.00", "-1", "1000000000", "1e999999999", "1e-999999999")) {
            assertThrows(IllegalArgumentException.class, () -> payment("bob@demo", amount, "1234"), amount);
        }
    }

    @Test
    void rejectsPayingYourself() {
        assertThrows(IllegalArgumentException.class, () -> payment("alice@demo", "1", "1234"));
    }

    @Test
    void rejectsMalformedAddressesAndPins() {
        assertThrows(IllegalArgumentException.class, () -> payment("not-a-vpa", "1", "1234"));
        assertThrows(IllegalArgumentException.class, () -> payment("Bob@demo", "1", "1234"));
        for (String pin : List.of("", "123", "12345", "abcd")) {
            assertThrows(IllegalArgumentException.class, () -> payment("bob@demo", "1", pin), pin);
        }
    }

    @Test
    void rejectsSigningTimesThatTheDatabaseCannotStore() {
        for (long millis : new long[] {Long.MIN_VALUE, -1, 253_402_300_800_000L, Long.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> signedAt(Instant.ofEpochMilli(millis)), "" + millis);
        }
        signedAt(Instant.EPOCH);
        signedAt(Instant.parse("9999-12-31T23:59:59.999Z"));
    }

    @Test
    void alwaysKeepsTwoDecimals() {
        assertEquals("250.00", payment("bob@demo", "250", "1234").amount().toPlainString());
        assertEquals("99.50", payment("bob@demo", "99.5", "1234").amount().toPlainString());
    }

    @Test
    void neverPrintsThePin() {
        assertFalse(payment("bob@demo", "1", "987654").toString().contains("987654"));
    }

    private static PaymentInstruction signedAt(Instant signedAt) {
        return new PaymentInstruction(new UUID(0, 1), "alice@demo", "bob@demo", BigDecimal.ONE, "1234", signedAt);
    }

    private static PaymentInstruction payment(String receiver, String amount, String pin) {
        return new PaymentInstruction(new UUID(0, 1), "alice@demo", receiver, new BigDecimal(amount), pin,
                Instant.EPOCH);
    }
}
