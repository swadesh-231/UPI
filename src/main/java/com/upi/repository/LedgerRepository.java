package com.upi.repository;

import com.upi.entity.LedgerEntry;
import org.springframework.data.repository.Repository;

public interface LedgerRepository extends Repository<LedgerEntry, Long> {

    LedgerEntry save(LedgerEntry entry);
}
