package com.olderadmin.repository;

import com.olderadmin.model.CertificateApplication;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface CertificateApplicationRepository extends JpaRepository<CertificateApplication, Long> {
    long countByStatus(String status);

    List<CertificateApplication> findByCreatedAtBetween(LocalDateTime start, LocalDateTime end);

    List<CertificateApplication> findByUserIdOrderByCreatedAtDesc(Long userId);
}
