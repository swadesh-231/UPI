package com.upi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @Column(length = 100)
    private String vpa;

    @Column(nullable = false, length = 100)
    private String holderName;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column(nullable = false, length = 100)
    private String pinHash;

    @Column(nullable = false, length = 500)
    private String devicePublicKey;

    @Column(nullable = false)
    private int wrongPinCount;

    private Instant pinLockedUntil;

    @Column(nullable = false)
    private Instant createdAt;

    protected Account() {
        // for JPA
    }

    public Account(String vpa, String holderName, BigDecimal openingBalance, String pinHash,
                   String devicePublicKey, Instant createdAt) {
        this.vpa = vpa;
        this.holderName = holderName;
        this.balance = openingBalance.setScale(2);
        this.pinHash = pinHash;
        this.devicePublicKey = devicePublicKey;
        this.createdAt = createdAt;
    }

    public boolean canPay(BigDecimal amount) {
        return balance.compareTo(amount) >= 0;
    }

    public void debit(BigDecimal amount) {
        if (!canPay(amount)) {
            throw new IllegalStateException("Balance is too low");
        }
        balance = balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        balance = balance.add(amount);
    }

    public boolean isPinLocked(Instant now) {
        return pinLockedUntil != null && now.isBefore(pinLockedUntil);
    }

    /** A PIN has only 4 or 6 digits, so without a lock it could be guessed. */
    public void recordWrongPin(Instant now, int maxWrongPins, Duration lock) {
        wrongPinCount++;
        if (wrongPinCount >= maxWrongPins) {
            pinLockedUntil = now.plus(lock);
            wrongPinCount = 0;
        }
    }

    public void recordCorrectPin() {
        wrongPinCount = 0;
        pinLockedUntil = null;
    }

    public void replaceDevice(String newDevicePublicKey) {
        devicePublicKey = newDevicePublicKey;
    }

    public String getVpa() {
        return vpa;
    }

    public String getHolderName() {
        return holderName;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public String getPinHash() {
        return pinHash;
    }

    public String getDevicePublicKey() {
        return devicePublicKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
