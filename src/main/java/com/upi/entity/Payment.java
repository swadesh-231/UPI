package com.upi.entity;

import com.upi.packet.PaymentInstruction;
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
import java.util.UUID;

/**
 * The one final result of a signed payment. The database allows a single row per sender and payment id, and that
 * constraint is what "settles exactly once" rests on.
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private UUID paymentId;

    @Column(nullable = false, length = 100)
    private String senderVpa;

    @Column(nullable = false, length = 100)
    private String receiverVpa;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private RejectionReason rejectionReason;

    @Column(nullable = false)
    private Instant signedAt;

    @Column(nullable = false)
    private Instant processedAt;

    /** The sender's key at that moment. A later phone has a different one. */
    @Column(nullable = false, length = 500)
    private String devicePublicKey;

    @Column(nullable = false, length = 64)
    private String bridgeId;

    @Column(nullable = false)
    private int hops;

    protected Payment() {
        // for JPA
    }

    /**
     * @param devicePublicKey the key that verified the signature
     * @param rejectionReason null if the payment settled
     */
    public Payment(PaymentInstruction instruction, String devicePublicKey, RejectionReason rejectionReason,
                   Instant processedAt, String bridgeId, int hops) {
        this.paymentId = instruction.paymentId();
        this.senderVpa = instruction.senderVpa();
        this.receiverVpa = instruction.receiverVpa();
        this.amount = instruction.amount();
        this.signedAt = instruction.signedAt();
        this.devicePublicKey = devicePublicKey;
        this.status = rejectionReason == null ? PaymentStatus.SETTLED : PaymentStatus.REJECTED;
        this.rejectionReason = rejectionReason;
        this.processedAt = processedAt;
        this.bridgeId = bridgeId;
        this.hops = hops;
    }

    /**
     * True for a copy of this payment, false for another payment that reuses its id. The PIN is not compared, because
     * it is not stored.
     */
    public boolean isResultOf(PaymentInstruction instruction) {
        return paymentId.equals(instruction.paymentId())
                && senderVpa.equals(instruction.senderVpa())
                && receiverVpa.equals(instruction.receiverVpa())
                && amount.compareTo(instruction.amount()) == 0
                && signedAt.equals(instruction.signedAt());
    }

    public Long getId() {
        return id;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public String getSenderVpa() {
        return senderVpa;
    }

    public String getReceiverVpa() {
        return receiverVpa;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public RejectionReason getRejectionReason() {
        return rejectionReason;
    }

    public Instant getSignedAt() {
        return signedAt;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }

    public String getDevicePublicKey() {
        return devicePublicKey;
    }

    public String getBridgeId() {
        return bridgeId;
    }

    public int getHops() {
        return hops;
    }
}
