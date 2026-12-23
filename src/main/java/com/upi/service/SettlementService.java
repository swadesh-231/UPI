package com.upi.service;

import com.upi.config.UpiProperties;
import com.upi.entity.Account;
import com.upi.entity.LedgerEntry;
import com.upi.entity.Payment;
import com.upi.entity.RejectionReason;
import com.upi.exception.ApiException;
import com.upi.packet.PaymentInstruction;
import com.upi.repository.AccountRepository;
import com.upi.repository.LedgerRepository;
import com.upi.repository.PaymentRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gives each signed payment exactly one final result.
 *
 * <p>All copies of a payment compete for the sender's row lock. The first one writes the result; every later copy
 * waits, then finds that result and returns it. The balance change, its ledger entries and the result are in one
 * transaction, so a crash leaves all or nothing, and the packet can simply be uploaded again.
 */
@Service
public class SettlementService {

    private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

    private final AccountRepository accounts;
    private final PaymentRepository payments;
    private final LedgerRepository ledger;
    private final PasswordEncoder pinEncoder;
    private final UpiProperties.Settlement rules;
    private final Clock clock;

    public SettlementService(AccountRepository accounts, PaymentRepository payments, LedgerRepository ledger,
                             PasswordEncoder pinEncoder, UpiProperties properties, Clock clock) {
        this.accounts = accounts;
        this.payments = payments;
        this.ledger = ledger;
        this.pinEncoder = pinEncoder;
        this.rules = properties.settlement();
        this.clock = clock;
    }

    /** @param verified the caller's check of signature and PIN, made before the lock */
    @Transactional
    public SettlementResult settle(
            PaymentInstruction instruction, VerifiedSender verified, String bridgeId, int hops) {
        List<Account> locked = accounts.lockAll(List.of(instruction.senderVpa(), instruction.receiverVpa()));
        Account sender = find(locked, instruction.senderVpa()).orElseThrow(ApiException::senderNotVerified);
        Optional<Account> receiver = find(locked, instruction.receiverVpa());

        // Must come after the lock: only then is a copy that arrived a moment earlier already visible.
        Optional<Payment> earlier =
                payments.findBySenderVpaAndPaymentId(instruction.senderVpa(), instruction.paymentId());
        if (earlier.isPresent()) {
            return SettlementResult.ofCopy(instruction, earlier.get());
        }

        // The phone may have been replaced after the caller read its key. A replaced key cannot make a new payment.
        if (!sender.getDevicePublicKey().equals(verified.deviceKey())) {
            throw ApiException.senderNotVerified();
        }

        Instant now = clock.instant();
        RejectionReason rejection = check(instruction, verified, sender, receiver, now);
        Payment payment = payments.save(new Payment(
                instruction, verified.deviceKey(), rejection, now, bridgeId, hops));
        if (rejection == null) {
            sender.debit(instruction.amount());
            receiver.orElseThrow().credit(instruction.amount());
            ledger.save(LedgerEntry.debit(payment));
            ledger.save(LedgerEntry.credit(payment));
        }
        log.info("Payment {} {} {}", payment.getPaymentId(), payment.getStatus(), rejection == null ? "" : rejection);
        return SettlementResult.ofFirst(payment);
    }

    /** @return null if the payment can settle */
    private RejectionReason check(PaymentInstruction instruction, VerifiedSender verified, Account sender,
                                  Optional<Account> receiver, Instant now) {
        Duration age = Duration.between(instruction.signedAt(), now);
        if (age.compareTo(rules.maxPacketAge()) > 0) {
            return RejectionReason.EXPIRED;
        }
        if (age.negated().compareTo(rules.maxClockAhead()) > 0) {
            return RejectionReason.SIGNED_IN_FUTURE;
        }
        if (sender.isPinLocked(now)) {
            return RejectionReason.PIN_LOCKED;
        }
        if (!isPinCorrect(instruction, verified, sender)) {
            sender.recordWrongPin(now, rules.maxWrongPins(), rules.pinLock());
            return RejectionReason.WRONG_PIN;
        }
        sender.recordCorrectPin();
        if (receiver.isEmpty()) {
            return RejectionReason.UNKNOWN_RECEIVER;
        }
        if (!sender.canPay(instruction.amount())) {
            return RejectionReason.INSUFFICIENT_FUNDS;
        }
        return null;
    }

    /** BCrypt is slow, so it runs here, under the lock, only if the PIN was changed since the caller checked it. */
    private boolean isPinCorrect(PaymentInstruction instruction, VerifiedSender verified, Account sender) {
        return sender.getPinHash().equals(verified.pinHash())
                ? verified.pinMatches()
                : pinEncoder.matches(instruction.pin(), sender.getPinHash());
    }

    private static Optional<Account> find(List<Account> accounts, String vpa) {
        return accounts.stream().filter(account -> account.getVpa().equals(vpa)).findFirst();
    }
}
