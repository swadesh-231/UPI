package com.upi.service;

import com.upi.entity.Payment;
import com.upi.repository.PaymentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentQueryService {

    private final PaymentRepository payments;

    public PaymentQueryService(PaymentRepository payments) {
        this.payments = payments;
    }

    /** Newest first. @param vpa optional; keeps only payments sent or received by this account */
    @Transactional(readOnly = true)
    public Page<Payment> list(String vpa, int page, int size) {
        PageRequest newestFirst = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return vpa == null ? payments.findAll(newestFirst) : payments.findByVpa(vpa, newestFirst);
    }
}
