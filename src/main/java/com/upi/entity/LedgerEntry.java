package com.upi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/**
 * One change of one balance. The entries of an account add up to its balance, and the two entries of a payment add up
 * to zero. Entries are never changed; a trigger in the database refuses it.
 */
@Entity
@Immutable
@Table(name = "ledger_entries")
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String accountVpa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LedgerEntryType entryType;

    /** The row in payments, not the id chosen by the phone. Null for an opening balance. */
    private Long paymentId;

    /** Negative when money leaves the account. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private Instant createdAt;

    protected LedgerEntry() {
        // for JPA
    }

    private LedgerEntry(String accountVpa, LedgerEntryType entryType, Long paymentId, BigDecimal amount,
                        Instant createdAt) {
        this.accountVpa = accountVpa;
        this.entryType = entryType;
        this.paymentId = paymentId;
        this.amount = amount;
        this.createdAt = createdAt;
    }

    public static LedgerEntry opening(Account account) {
        return new LedgerEntry(
                account.getVpa(), LedgerEntryType.OPENING, null, account.getBalance(), account.getCreatedAt());
    }

    /** @param payment already saved, so it has an id */
    public static LedgerEntry debit(Payment payment) {
        return new LedgerEntry(payment.getSenderVpa(), LedgerEntryType.DEBIT, payment.getId(),
                payment.getAmount().negate(), payment.getProcessedAt());
    }

    /** @param payment already saved, so it has an id */
    public static LedgerEntry credit(Payment payment) {
        return new LedgerEntry(payment.getReceiverVpa(), LedgerEntryType.CREDIT, payment.getId(),
                payment.getAmount(), payment.getProcessedAt());
    }
}
