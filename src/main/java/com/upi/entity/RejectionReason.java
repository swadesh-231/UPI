package com.upi.entity;

public enum RejectionReason {
    EXPIRED,
    SIGNED_IN_FUTURE,
    PIN_LOCKED,
    WRONG_PIN,
    UNKNOWN_RECEIVER,
    INSUFFICIENT_FUNDS
}
