package com.olderadmin.repository;

import com.olderadmin.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByMobile(String mobile);

    Optional<UserAccount> findByIdCardNo(String idCardNo);

    List<UserAccount> findByUserTypeOrderByCreatedAtDesc(String userType);

    List<UserAccount> findByUserTypeAndVerifyStatusOrderByCreatedAtDesc(String userType, String verifyStatus);

    long countByUserTypeAndVerifyStatus(String userType, String verifyStatus);

    long countByUserTypeAndVerifyStatusAndCreatedAtBetween(String userType,
                                                           String verifyStatus,
                                                           LocalDateTime start,
                                                           LocalDateTime end);
}
