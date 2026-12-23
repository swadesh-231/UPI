package com.upi.repository;

import com.upi.entity.Payment;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findBySenderVpaAndPaymentId(String senderVpa, UUID paymentId);

    @Query("select p from Payment p where p.senderVpa = ?1 or p.receiverVpa = ?1")
    Page<Payment> findByVpa(String vpa, Pageable page);
}
