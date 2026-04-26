package com.upi.ledger;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Seeds the demo account ledger on first startup. Idempotent — does nothing
 * if the table already has rows.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AccountSeeder implements ApplicationRunner {

    private final AccountRepository accounts;

    @Override
    public void run(ApplicationArguments args) {
        if (accounts.count() > 0) return;

        accounts.saveAll(List.of(
                Account.builder().vpa("alice@demo").holderName("Alice").balance(new BigDecimal("5000.00")).build(),
                Account.builder().vpa("bob@demo")  .holderName("Bob")  .balance(new BigDecimal("1000.00")).build(),
                Account.builder().vpa("carol@demo").holderName("Carol").balance(new BigDecimal("2500.00")).build(),
                Account.builder().vpa("dave@demo") .holderName("Dave") .balance(new BigDecimal("500.00")) .build()
        ));
        log.info("Seeded 4 demo accounts");
    }
}
