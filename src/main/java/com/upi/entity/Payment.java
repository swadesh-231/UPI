package com.upi.entity;

import com.upi.entity.enums.PaymentStatus;
import com.upi.entity.enums.RejectionReason;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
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

    @Column(nullable = false, length = 500)
    private String devicePublicKey;

    @Column(nullable = false, length = 64)
    private String bridgeId;

    @Column(nullable = false)
    private int hops;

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

    public boolean isResultOf(PaymentInstruction instruction) {
        return paymentId.equals(instruction.paymentId())
                && senderVpa.equals(instruction.senderVpa())
                && receiverVpa.equals(instruction.receiverVpa())
                && amount.compareTo(instruction.amount()) == 0
                && signedAt.equals(instruction.signedAt());
    }
}
