package com.quizverse.payment.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CreditPackageRepository extends JpaRepository<CreditPackage, String> {
    List<CreditPackage> findByActiveTrueOrderBySortOrder();

    List<CreditPackage> findAllByOrderBySortOrder();
}
