package com.upi.service;

import com.upi.dto.CreateAccountRequest;
import com.upi.entity.Account;
import com.upi.exception.ApiException;
import com.upi.packet.DeviceKeys;
import com.upi.repository.AccountRepository;
import java.time.Clock;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final PasswordEncoder pinEncoder;
    private final Clock clock;

    public AccountService(AccountRepository accounts, PasswordEncoder pinEncoder, Clock clock) {
        this.accounts = accounts;
        this.pinEncoder = pinEncoder;
        this.clock = clock;
    }

    @Transactional
    public Account create(CreateAccountRequest request) {
        try {
            DeviceKeys.fromBase64(request.devicePublicKey());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_DEVICE_KEY", "devicePublicKey is not a P-256 public key");
        }
        if (accounts.existsById(request.vpa())) {
            throw ApiException.accountExists(request.vpa());
        }
        return accounts.save(new Account(request.vpa(), request.holderName(), request.openingBalance(),
                pinEncoder.encode(request.pin()), request.devicePublicKey(), clock.instant()));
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
    @Transactional
    public void createOrReplaceDevice(CreateAccountRequest request) {
        accounts.findById(request.vpa()).ifPresentOrElse(
                account -> account.replaceDevice(request.devicePublicKey()),
                () -> create(request));
    }
}
