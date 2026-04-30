package com.olderadmin.repository;

import com.olderadmin.model.ElderReviewHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ElderReviewHistoryRepository extends JpaRepository<ElderReviewHistory, Long> {
    List<ElderReviewHistory> findByUserIdOrderByCreatedAtDesc(Long userId);
}
