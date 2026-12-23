package com.upi.entity;

import com.upi.entity.enums.LedgerEntryType;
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
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "ledger_entries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String accountVpa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LedgerEntryType entryType;

    private Long paymentId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private Instant createdAt;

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

    public static LedgerEntry debit(Payment payment) {
        return new LedgerEntry(payment.getSenderVpa(), LedgerEntryType.DEBIT, payment.getId(),
                payment.getAmount().negate(), payment.getProcessedAt());
    }

    public static LedgerEntry credit(Payment payment) {
        return new LedgerEntry(payment.getReceiverVpa(), LedgerEntryType.CREDIT, payment.getId(),
                payment.getAmount(), payment.getProcessedAt());
    }
}
