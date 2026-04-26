package com.upi.service.impl;

import com.upi.entity.Account;
import com.upi.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/** Seeds 4 demo accounts on first startup. Idempotent — skips if rows exist. */
@Component
@RequiredArgsConstructor
@Slf4j
public class AccountSeeder implements ApplicationRunner {

    private final AccountRepository accounts;

    @Override
    public void run(ApplicationArguments args) {
        if (accounts.count() > 0) return;

        accounts.saveAll(List.of(
                newAccount("alice@demo", "Alice", "5000.00"),
                newAccount("bob@demo",   "Bob",   "1000.00"),
                newAccount("carol@demo", "Carol", "2500.00"),
                newAccount("dave@demo",  "Dave",   "500.00")
        ));
        log.info("Seeded 4 demo accounts");
    }

    private static Account newAccount(String vpa, String name, String balance) {
        Account a = new Account();
        a.setVpa(vpa);
        a.setHolderName(name);
        a.setBalance(new BigDecimal(balance));
        return a;
    }
}
