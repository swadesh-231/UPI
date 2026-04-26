package com.upi.service.impl;

import com.upi.entity.Account;
import com.upi.entity.PaymentInstruction;
import com.upi.entity.Transaction;
import com.upi.repository.AccountRepository;
import com.upi.repository.TransactionRepository;
import com.upi.service.SettlementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class SettlementServiceImpl implements SettlementService {

    private final AccountRepository accounts;
    private final TransactionRepository transactions;

    @Override
    @Transactional
    public Transaction settle(PaymentInstruction instruction, String packetHash,
                              String bridgeNodeId, int hopCount) {

        Account sender = accounts.findById(instruction.getSenderVpa())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown sender VPA: " + instruction.getSenderVpa()));

        Account receiver = accounts.findById(instruction.getReceiverVpa())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown receiver VPA: " + instruction.getReceiverVpa()));

        BigDecimal amount = instruction.getAmount();
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }

        if (sender.getBalance().compareTo(amount) < 0) {
            log.warn("Insufficient balance: {} has ₹{}, tried to send ₹{}",
                    sender.getVpa(), sender.getBalance(), amount);
            return recordRejected(instruction, packetHash, bridgeNodeId, hopCount);
        }

        sender.setBalance(sender.getBalance().subtract(amount));
        receiver.setBalance(receiver.getBalance().add(amount));
        accounts.save(sender);
        accounts.save(receiver);

        Transaction tx = Transaction.builder()
                .packetHash(packetHash)
                .senderVpa(instruction.getSenderVpa())
                .receiverVpa(instruction.getReceiverVpa())
                .amount(amount)
                .signedAt(Instant.ofEpochMilli(instruction.getSignedAt()))
                .settledAt(Instant.now())
                .bridgeNodeId(bridgeNodeId)
                .hopCount(hopCount)
                .status(Transaction.Status.SETTLED)
                .build();
        transactions.save(tx);

        log.info("SETTLED ₹{} from {} to {} (packetHash={}..., bridge={}, hops={})",
                amount, sender.getVpa(), receiver.getVpa(),
                packetHash.substring(0, 12), bridgeNodeId, hopCount);

        return tx;
    }

    private Transaction recordRejected(PaymentInstruction instruction, String packetHash,
                                       String bridgeNodeId, int hopCount) {
        Transaction tx = Transaction.builder()
                .packetHash(packetHash)
                .senderVpa(instruction.getSenderVpa())
                .receiverVpa(instruction.getReceiverVpa())
                .amount(instruction.getAmount())
                .signedAt(Instant.ofEpochMilli(instruction.getSignedAt()))
                .settledAt(Instant.now())
                .bridgeNodeId(bridgeNodeId)
                .hopCount(hopCount)
                .status(Transaction.Status.REJECTED)
                .build();
        return transactions.save(tx);
    }
}
