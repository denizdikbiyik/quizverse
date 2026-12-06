package com.quizverse.attempt.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttemptRepository extends JpaRepository<Attempt, UUID> {

    /** Row lock: concurrent answer saves / submit of the same attempt are serialized instead of failing. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Attempt a where a.id = :id")
    Optional<Attempt> lockById(UUID id);

    Page<Attempt> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    Optional<Attempt> findFirstByUserIdAndQuizIdAndStatusInOrderByCreatedAtDesc(String userId, String quizId,
                                                                             Collection<Attempt.Status> statuses);

    Optional<Attempt> findFirstByUserIdAndQuizIdAndStatusIn(String userId, String quizId, Collection<Attempt.Status> statuses);

    @Query("select count(a) from Attempt a where a.userId = :userId and a.quizId = :quizId " +
            "and a.status in (com.quizverse.attempt.domain.Attempt.Status.SUBMITTED, com.quizverse.attempt.domain.Attempt.Status.EXPIRED) " +
            "and a.id <> :excludeId")
    long countCompleted(String userId, String quizId, UUID excludeId);

    @Query("select a.id from Attempt a where a.status = com.quizverse.attempt.domain.Attempt.Status.ACTIVE and a.deadline < :now")
    List<UUID> findOverdue(Instant now);

    @Query("select a.id from Attempt a where a.status = com.quizverse.attempt.domain.Attempt.Status.PENDING and a.createdAt < :before")
    List<UUID> findStalePending(Instant before);

    Page<Attempt> findByPendingReviewTrueOrderBySubmittedAtAsc(Pageable pageable);

    long countByStatus(Attempt.Status status);

    long countByCreatedAtAfter(Instant since);

    long countByStatusInAndSubmittedAtAfter(Collection<Attempt.Status> statuses, Instant since);
}
