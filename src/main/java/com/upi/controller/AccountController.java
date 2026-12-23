package com.upi.controller;

import com.upi.dto.AccountResponse;
import com.upi.dto.CreateAccountRequest;
import com.upi.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
@Tag(name = "3. Accounts", description = "Operator only")
public class AccountController {

    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Open an account and register the customer's phone")
    public AccountResponse create(@Valid @RequestBody CreateAccountRequest request) {
        return AccountResponse.of(accounts.create(request));
    }

    @GetMapping
    @Operation(summary = "List accounts with balances")
    public List<AccountResponse> list() {
        return accounts.list().stream().map(AccountResponse::of).toList();
    }

    @GetMapping("/{vpa}")
    @Operation(summary = "Get one account")
    public AccountResponse get(@PathVariable("vpa") String vpa) {
        return AccountResponse.of(accounts.get(vpa));
    }
}
