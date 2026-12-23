package com.upi.service;

import com.upi.dto.CreateAccountRequest;
import com.upi.entity.Account;
import com.upi.entity.LedgerEntry;
import com.upi.exception.ApiException;
import com.upi.packet.DeviceKeys;
import com.upi.repository.AccountRepository;
import com.upi.repository.LedgerRepository;
import java.time.Clock;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final LedgerRepository ledger;
    private final TransactionOperations transaction;
    private final PasswordEncoder pinEncoder;
    private final Clock clock;

    public AccountService(AccountRepository accounts, LedgerRepository ledger, TransactionOperations transaction,
                          PasswordEncoder pinEncoder, Clock clock) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.transaction = transaction;
        this.pinEncoder = pinEncoder;
        this.clock = clock;
    }

    /** The transaction starts after the slow PIN hash, so hashing does not occupy a database connection. */
    public Account create(CreateAccountRequest request) {
        try {
            DeviceKeys.fromBase64(request.devicePublicKey());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_DEVICE_KEY", "devicePublicKey is not a P-256 public key");
        }
        Account account = new Account(request.vpa(), request.holderName(), request.openingBalance(),
                pinEncoder.encode(request.pin()), request.devicePublicKey(), clock.instant());
        transaction.executeWithoutResult(status -> {
            int created = accounts.insertIfAbsent(account.getVpa(), account.getHolderName(), account.getBalance(),
                    account.getPinHash(), account.getDevicePublicKey(), account.getCreatedAt());
            if (created == 0) {
                throw ApiException.accountExists(request.vpa());
            }
            ledger.save(LedgerEntry.opening(account));
        });
        return account;
    }

    @Transactional(readOnly = true)
    public Account get(String vpa) {
        return accounts.findById(vpa).orElseThrow(() -> ApiException.accountNotFound(vpa));
    }

    @Transactional(readOnly = true)
    public List<Account> list() {
        return accounts.findAll(Sort.by("vpa"));
    }

    /** Creates a demo account, or gives an existing one the key of its new simulated phone. */
    public void createOrReplaceDevice(CreateAccountRequest request) {
        if (accounts.replaceDevicePublicKey(request.vpa(), request.devicePublicKey()) == 0) {
            create(request);
        }
    }
}
