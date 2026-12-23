package com.upi.packet;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * What the sender approves on their phone. The phone signs these bytes, so nobody else can change them.
 *
 * <p>Every rule about a well-formed payment lives in this constructor. The server rebuilds the object from the
 * decrypted bytes, so a hand-made packet goes through the same checks as one built by the app.
 *
 * @param paymentId chosen by the phone; together with the sender it identifies the payment for ever
 */
public record PaymentInstruction(
        UUID paymentId,
        String senderVpa,
        String receiverVpa,
        BigDecimal amount,
        String pin,
        Instant signedAt) {

    public static final String VPA_REGEX = "[a-z0-9._-]{2,64}@[a-z]{2,32}";
    public static final String PIN_REGEX = "\\d{4}|\\d{6}";

    private static final Pattern VPA = Pattern.compile(VPA_REGEX);
    private static final Pattern PIN = Pattern.compile(PIN_REGEX);
    private static final Pattern AMOUNT = Pattern.compile("\\d{1,9}\\.\\d{2}");
    /** Far wider than any real clock error, but always a time that the database can store. */
    private static final Instant EARLIEST = Instant.EPOCH;
    private static final Instant LATEST = Instant.parse("9999-12-31T23:59:59.999Z");

    public PaymentInstruction {
        require(paymentId != null, "paymentId is required");
        require(senderVpa != null && VPA.matcher(senderVpa).matches(), "sender VPA is not valid");
        require(receiverVpa != null && VPA.matcher(receiverVpa).matches(), "receiver VPA is not valid");
        require(!senderVpa.equals(receiverVpa), "sender and receiver must be different");
        require(pin != null && PIN.matcher(pin).matches(), "PIN must be 4 or 6 digits");
        require(signedAt != null, "signedAt is required");
        require(!signedAt.isBefore(EARLIEST) && !signedAt.isAfter(LATEST), "signedAt is out of range");
        require(amount != null && amount.signum() > 0, "amount must be positive");
        // Reject extra decimals instead of rounding them: rounding both sides of a transfer can create money.
        require(amount.scale() <= 2, "amount can have at most 2 decimals");
        require((long) amount.precision() - amount.scale() <= 9, "amount is too large");
        amount = amount.setScale(2);
        signedAt = signedAt.truncatedTo(ChronoUnit.MILLIS);
    }

    byte[] toBytes() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(160);
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeLong(paymentId.getMostSignificantBits());
            out.writeLong(paymentId.getLeastSignificantBits());
            out.writeUTF(senderVpa);
            out.writeUTF(receiverVpa);
            out.writeUTF(amount.toPlainString());
            out.writeUTF(pin);
            out.writeLong(signedAt.toEpochMilli());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    static PaymentInstruction fromBytes(byte[] bytes) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            UUID paymentId = new UUID(in.readLong(), in.readLong());
            String sender = in.readUTF();
            String receiver = in.readUTF();
            String amount = in.readUTF();
            require(AMOUNT.matcher(amount).matches(), "amount is not in the expected format");
            String pin = in.readUTF();
            Instant signedAt = Instant.ofEpochMilli(in.readLong());
            require(in.read() == -1, "unexpected data after the payment");
            return new PaymentInstruction(paymentId, sender, receiver, new BigDecimal(amount), pin, signedAt);
        } catch (IOException | RuntimeException e) {
            throw PacketException.unreadable(e);
        }
    }

    /** Leaves the PIN out, so logging a payment can never leak it. */
    @Override
    public String toString() {
        return "PaymentInstruction[paymentId=%s, sender=%s, receiver=%s, amount=%s, signedAt=%s]"
                .formatted(paymentId, senderVpa, receiverVpa, amount, signedAt);
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalArgumentException(message);
        }
    }
}
