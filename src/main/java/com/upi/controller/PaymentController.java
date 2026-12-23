package com.upi.controller;

import com.upi.dto.PageResponse;
import com.upi.dto.PaymentResponse;
import com.upi.packet.PaymentInstruction;
import com.upi.service.PaymentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "4. Payments", description = "Operator only")
public class PaymentController {

    private final PaymentQueryService payments;

    public PaymentController(PaymentQueryService payments) {
        this.payments = payments;
    }

    @GetMapping
    @Operation(summary = "List payments, newest first", description = "Includes rejected payments and the reason.")
    public PageResponse<PaymentResponse> list(
            @RequestParam(name = "vpa", required = false)
            @Pattern(regexp = PaymentInstruction.VPA_REGEX, message = "must look like name@bank") String vpa,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(1_000_000) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.of(payments.list(vpa, page, size), PaymentResponse::of);
    }
}
