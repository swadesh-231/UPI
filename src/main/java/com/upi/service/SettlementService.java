package com.upi.service;

import com.upi.entity.PaymentInstruction;
import com.upi.entity.Transaction;

/** Performs the atomic ledger debit/credit for one payment. */
public interface SettlementService {

    Transaction settle(PaymentInstruction instruction, String packetHash,
                       String bridgeNodeId, int hopCount);
}
