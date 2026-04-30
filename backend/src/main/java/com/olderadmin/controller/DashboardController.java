package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.model.CertificateApplication;
import com.olderadmin.model.Reservation;
import com.olderadmin.repository.AdminUserRepository;
import com.olderadmin.repository.CertificateApplicationRepository;
import com.olderadmin.repository.ReservationRepository;
import com.olderadmin.repository.VenueRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final AdminUserRepository adminUserRepository;
    private final VenueRepository venueRepository;
    private final ReservationRepository reservationRepository;
    private final CertificateApplicationRepository certificateApplicationRepository;

    public DashboardController(AdminUserRepository adminUserRepository,
                               VenueRepository venueRepository,
                               ReservationRepository reservationRepository,
                               CertificateApplicationRepository certificateApplicationRepository) {
        this.adminUserRepository = adminUserRepository;
        this.venueRepository = venueRepository;
        this.reservationRepository = reservationRepository;
        this.certificateApplicationRepository = certificateApplicationRepository;
    }

    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview() {
        return ApiResponse.ok(Map.of(
                "userCount", adminUserRepository.count(),
                "venueCount", venueRepository.count(),
                "reservationCount", reservationRepository.count(),
                "reservationPending", reservationRepository.countByStatus("PENDING"),
                "reservationApproved", reservationRepository.countByStatus("APPROVED"),
                "reservationRejected", reservationRepository.countByStatus("REJECTED"),
                "certificateCount", certificateApplicationRepository.count(),
                "certificatePending", certificateApplicationRepository.countByStatus("PENDING")
        ));
    }

    @GetMapping("/trend")
    public ApiResponse<Map<String, Object>> trend() {
        LocalDate today = LocalDate.now();
        LocalDate startDay = today.minusDays(6);
        LocalDateTime start = startDay.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();

        List<Reservation> reservations = reservationRepository.findByCreatedAtBetween(start, end);
        List<CertificateApplication> applications = certificateApplicationRepository.findByCreatedAtBetween(start, end);

        Map<LocalDate, Long> reservationDaily = new HashMap<>();
        Map<LocalDate, Long> certificateDaily = new HashMap<>();
        for (Reservation item : reservations) {
            LocalDate d = item.getCreatedAt().toLocalDate();
            reservationDaily.put(d, reservationDaily.getOrDefault(d, 0L) + 1);
        }
        for (CertificateApplication item : applications) {
            LocalDate d = item.getCreatedAt().toLocalDate();
            certificateDaily.put(d, certificateDaily.getOrDefault(d, 0L) + 1);
        }

        List<String> days = new ArrayList<>();
        List<Long> reservationValues = new ArrayList<>();
        List<Long> certificateValues = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate day = startDay.plusDays(i);
            days.add(day.toString());
            reservationValues.add(reservationDaily.getOrDefault(day, 0L));
            certificateValues.add(certificateDaily.getOrDefault(day, 0L));
        }

        return ApiResponse.ok(Map.of(
                "days", days,
                "reservationValues", reservationValues,
                "certificateValues", certificateValues
        ));
    }
}
