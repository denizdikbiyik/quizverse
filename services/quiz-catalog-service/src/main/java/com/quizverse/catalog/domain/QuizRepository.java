package com.quizverse.catalog.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface QuizRepository extends MongoRepository<Quiz, String> {
    long countByStatus(Quiz.Status status);

    long countByCategoryIdOrSubcategoryId(String categoryId, String subcategoryId);
}
