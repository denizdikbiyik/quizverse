package com.quizverse.wallet.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface WalletRepository extends JpaRepository<Wallet, String> {

    /** Creates an empty wallet if missing (race-free upsert). */
    @Modifying
    @Query(value = "INSERT INTO wallet (user_id, balance, version, updated_at) VALUES (:userId, 0, 0, now()) " +
            "ON CONFLICT (user_id) DO NOTHING", nativeQuery = true)
    void ensureExists(String userId);

    /** Row lock: credit operations of the same user are serialized (no lost updates / double spend). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.userId = :userId")
    Optional<Wallet> lockByUserId(String userId);

    @Query("select coalesce(sum(w.balance), 0) from Wallet w")
    long totalBalance();
}
