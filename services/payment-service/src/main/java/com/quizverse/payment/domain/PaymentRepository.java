package com.quizverse.payment.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByUserIdAndIdempotencyKey(String userId, String key);

    Page<Payment> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    Page<Payment> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query("select coalesce(sum(p.amountCents), 0) from Payment p where p.status = com.quizverse.payment.domain.Payment.Status.SUCCEEDED and p.completedAt >= :since")
    long revenueSince(Instant since);

    long countByStatusAndCreatedAtAfter(Payment.Status status, Instant since);
}
