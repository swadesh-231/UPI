package com.upi.packet;

/** The server could not get a payment out of a packet. */
public class PacketException extends RuntimeException {

    public enum Reason { UNREADABLE, UNKNOWN_SERVER_KEY }

    private final Reason reason;

    private PacketException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    /** One message for every kind of damage, so an attacker cannot learn which decryption step failed. */
    static PacketException unreadable(Throwable cause) {
        return new PacketException(Reason.UNREADABLE, "The packet is damaged or was not made for this server", cause);
    }

    static PacketException unknownServerKey() {
        return new PacketException(Reason.UNKNOWN_SERVER_KEY,
                "The packet was encrypted with a server key that is no longer in use", null);
    }

    public Reason reason() {
        return reason;
    }
}
