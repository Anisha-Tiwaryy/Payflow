package com.anisha.payflow.payment.repository;

import com.anisha.payflow.payment.domain.Payment;
import com.anisha.payflow.payment.domain.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    @Query("select coalesce(sum(p.amount), 0) from Payment p "
            + "where p.customerId = :customerId and p.createdAt >= :since and p.status <> :excluded")
    BigDecimal sumAmountSince(@Param("customerId") String customerId,
                              @Param("since") Instant since,
                              @Param("excluded") PaymentStatus excluded);

    long countByCustomerIdAndCreatedAtGreaterThanEqualAndStatusNot(String customerId, Instant since,
                                                                    PaymentStatus excluded);
}
