package com.upi.dto;

import com.upi.entity.Account;
import java.math.BigDecimal;
import java.time.Instant;

public record AccountResponse(String vpa, String holderName, BigDecimal balance, Instant createdAt) {

    public static AccountResponse of(Account account) {
        return new AccountResponse(
                account.getVpa(), account.getHolderName(), account.getBalance(), account.getCreatedAt());
    }
}
