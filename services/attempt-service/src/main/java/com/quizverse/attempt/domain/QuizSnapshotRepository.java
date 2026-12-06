package com.quizverse.attempt.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizSnapshotRepository extends JpaRepository<QuizSnapshot, String> {
}
