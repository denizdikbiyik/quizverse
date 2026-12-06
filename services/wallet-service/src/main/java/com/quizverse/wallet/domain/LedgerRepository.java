package com.quizverse.wallet.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.UUID;

public interface LedgerRepository extends JpaRepository<LedgerEntry, UUID> {

    boolean existsByIdempotencyKey(String key);

    Page<LedgerEntry> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    @Query("select coalesce(sum(l.delta), 0) from LedgerEntry l where l.userId = :userId")
    long sumByUser(String userId);

    @Query("select coalesce(sum(l.delta), 0) from LedgerEntry l where l.delta > 0 and l.createdAt >= :since")
    long issuedSince(Instant since);

    @Query("select coalesce(-sum(l.delta), 0) from LedgerEntry l where l.delta < 0 and l.createdAt >= :since")
    long spentSince(Instant since);
}
