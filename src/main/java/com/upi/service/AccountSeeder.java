package com.upi.service;

import com.upi.model.Account;
import com.upi.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Seeds the demo account ledger on first startup. Idempotent — does nothing
 * if the table already has rows (e.g. on a reload against a non-volatile DB).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AccountSeeder implements ApplicationRunner {

    private final AccountRepository accounts;

    @Override
    public void run(org.springframework.boot.ApplicationArguments args) {
        if (accounts.count() > 0) return;

        accounts.saveAll(List.of(
                new Account("alice@demo", "Alice", new BigDecimal("5000.00")),
                new Account("bob@demo",   "Bob",   new BigDecimal("1000.00")),
                new Account("carol@demo", "Carol", new BigDecimal("2500.00")),
                new Account("dave@demo",  "Dave",  new BigDecimal("500.00"))
        ));
        log.info("Seeded 4 demo accounts");
    }
}
