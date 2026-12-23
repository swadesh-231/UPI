package com.upi.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final Duration LOCK = Duration.ofMinutes(15);

    private final Account account = new Account("alice@demo", "Alice", new BigDecimal("100"), "hash", "key", NOW);

    @Test
    void threeWrongPinsLockTheAccountForAWhile() {
        account.recordWrongPin(NOW, 3, LOCK);
        account.recordWrongPin(NOW, 3, LOCK);
        assertFalse(account.isPinLocked(NOW));

        account.recordWrongPin(NOW, 3, LOCK);

        assertTrue(account.isPinLocked(NOW.plus(Duration.ofMinutes(14))));
        assertFalse(account.isPinLocked(NOW.plus(LOCK)));
    }

    @Test
    void aCorrectPinStartsTheCountAgain() {
        account.recordWrongPin(NOW, 3, LOCK);
        account.recordWrongPin(NOW, 3, LOCK);
        account.recordCorrectPin();
        account.recordWrongPin(NOW, 3, LOCK);

        assertFalse(account.isPinLocked(NOW));
    }

    @Test
    void theBalanceCannotGoBelowZero() {
        assertThrows(IllegalStateException.class, () -> account.debit(new BigDecimal("100.01")));
        account.debit(new BigDecimal("100.00"));
        assertEquals(new BigDecimal("0.00"), account.getBalance());
    }
}
