package com.olderadmin.repository;

import com.olderadmin.model.WechatBookingReminderPreference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WechatBookingReminderPreferenceRepository extends JpaRepository<WechatBookingReminderPreference, Long> {
    Optional<WechatBookingReminderPreference> findByBookingId(Long bookingId);

    Optional<WechatBookingReminderPreference> findByBookingIdAndTemplateId(Long bookingId, String templateId);

    List<WechatBookingReminderPreference> findByBookingIdIn(Collection<Long> bookingIds);
}
