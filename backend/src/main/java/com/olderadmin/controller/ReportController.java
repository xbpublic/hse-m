package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.model.Notification;
import com.olderadmin.repository.CertificateApplicationRepository;
import com.olderadmin.repository.NotificationRepository;
import com.olderadmin.repository.ReservationRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReservationRepository reservationRepository;
    private final CertificateApplicationRepository certificateApplicationRepository;
    private final NotificationRepository notificationRepository;

    public ReportController(ReservationRepository reservationRepository,
                            CertificateApplicationRepository certificateApplicationRepository,
                            NotificationRepository notificationRepository) {
        this.reservationRepository = reservationRepository;
        this.certificateApplicationRepository = certificateApplicationRepository;
        this.notificationRepository = notificationRepository;
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<Map<String, Object>> overview() {
        List<Notification> latestNotifications = notificationRepository.findTop5ByOrderByPublishTimeDesc();
        return ApiResponse.ok(Map.of(
                "reservationStatus", Map.of(
                        "pending", reservationRepository.countByStatus("PENDING"),
                        "approved", reservationRepository.countByStatus("APPROVED"),
                        "rejected", reservationRepository.countByStatus("REJECTED")
                ),
                "certificateStatus", Map.of(
                        "pending", certificateApplicationRepository.countByStatus("PENDING"),
                        "approved", certificateApplicationRepository.countByStatus("APPROVED"),
                        "rejected", certificateApplicationRepository.countByStatus("REJECTED")
                ),
                "latestNotifications", latestNotifications
        ));
    }
}
