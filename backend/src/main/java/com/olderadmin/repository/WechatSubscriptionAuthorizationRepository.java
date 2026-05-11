package com.olderadmin.repository;

import com.olderadmin.model.WechatSubscriptionAuthorization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WechatSubscriptionAuthorizationRepository extends JpaRepository<WechatSubscriptionAuthorization, Long> {
    Optional<WechatSubscriptionAuthorization> findByUserIdAndTemplateId(Long userId, String templateId);

    boolean existsByUserIdAndTemplateIdAndAuthStatusAndEnabledFlag(Long userId, String templateId, String authStatus, Integer enabledFlag);
}
