package com.upi.service;

import com.upi.entity.Payment;
import com.upi.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentQueryService {

    private final PaymentRepository payments;

    @Transactional(readOnly = true)
    public Page<Payment> list(String vpa, int page, int size) {
        PageRequest newestFirst = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return vpa == null ? payments.findAll(newestFirst) : payments.findByVpa(vpa, newestFirst);
    }
}
