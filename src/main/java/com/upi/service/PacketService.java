package com.upi.service;

import com.upi.entity.Payment;
import com.upi.exception.ApiException;
import com.upi.packet.DeviceKeys;
import com.upi.packet.PacketCrypto;
import com.upi.packet.PaymentInstruction;
import com.upi.packet.ServerKeys;
import com.upi.packet.SignedPayment;
import com.upi.repository.AccountRepository;
import com.upi.repository.PaymentRepository;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Handles one uploaded packet: open it, check who signed it, check the PIN, then settle it.
 *
 * <p>Deliberately not transactional. The slow cryptography, which includes BCrypt for the PIN, runs before any row is
 * locked, so payments to one busy receiver do not wait for it. A forged packet is refused without writing to the
 * database.
 */
@Service
public class PacketService {

    private final ServerKeys serverKeys;
    private final AccountRepository accounts;
    private final PaymentRepository payments;
    private final PasswordEncoder pinEncoder;
    private final SettlementService settlement;

    public PacketService(ServerKeys serverKeys, AccountRepository accounts, PaymentRepository payments,
                         PasswordEncoder pinEncoder, SettlementService settlement) {
        this.serverKeys = serverKeys;
        this.accounts = accounts;
        this.payments = payments;
        this.pinEncoder = pinEncoder;
        this.settlement = settlement;
    }

    public SettlementResult process(String payload, String bridgeId, int hops) {
        SignedPayment payment = PacketCrypto.open(decode(payload), serverKeys);
        PaymentInstruction instruction = payment.instruction();
        // Read the current key before looking for an earlier result. The other way round, a payment that settles
        // just before its phone is replaced could be missed by both reads.
        String currentKey = accounts.findDevicePublicKey(instruction.senderVpa())
                .orElseThrow(ApiException::senderNotVerified);

        Optional<Payment> earlier =
                payments.findBySenderVpaAndPaymentId(instruction.senderVpa(), instruction.paymentId());
        if (earlier.isPresent()) {
            // A result never changes, so this needs no lock. The key that made the payment may read its result even
            // if the customer has a new phone by now.
            requireSignature(payment, currentKey, earlier.get().getDevicePublicKey());
            return SettlementResult.ofCopy(instruction, earlier.get());
        }
        // A new payment needs the current key: the old phone may be stolen. "No earlier result" is only a first
        // look; SettlementService looks again under the lock and decides.
        requireSignature(payment, currentKey);
        String pinHash = accounts.findPinHash(instruction.senderVpa()).orElseThrow(ApiException::senderNotVerified);
        boolean pinMatches = pinEncoder.matches(instruction.pin(), pinHash);
        return settlement.settle(
                instruction, new VerifiedSender(currentKey, pinHash, pinMatches), bridgeId, hops);
    }

    private static void requireSignature(SignedPayment payment, String... allowedKeys) {
        if (Arrays.stream(allowedKeys).distinct().map(DeviceKeys::fromBase64).noneMatch(payment::isSignedBy)) {
            throw ApiException.senderNotVerified();
        }
    }

    private static byte[] decode(String payload) {
        try {
            return Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("PACKET_UNREADABLE", "The payload is not valid base64");
        }
    }
}
