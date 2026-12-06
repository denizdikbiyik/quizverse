package com.quizverse.user.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;

public interface UserRepository extends JpaRepository<UserProfile, String> {

    @Query("select u from UserProfile u where lower(u.email) like lower(concat('%', :q, '%')) " +
            "or lower(u.displayName) like lower(concat('%', :q, '%'))")
    Page<UserProfile> search(String q, Pageable pageable);

    long countByCreatedAtAfter(Instant since);
}
