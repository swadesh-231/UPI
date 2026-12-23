package com.upi.repository;

import com.upi.entity.LedgerEntry;
import org.springframework.data.repository.Repository;

/** Entries can only be added. Call it in the transaction that changes the balance. */
public interface LedgerRepository extends Repository<LedgerEntry, Long> {

    LedgerEntry save(LedgerEntry entry);
}
