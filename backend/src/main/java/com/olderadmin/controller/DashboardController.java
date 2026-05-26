package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.model.CertificateApplication;
import com.olderadmin.model.Reservation;
import com.olderadmin.repository.AdminUserRepository;
import com.olderadmin.repository.CertificateApplicationRepository;
import com.olderadmin.repository.ReservationRepository;
import com.olderadmin.repository.VenueRepository;
import com.olderadmin.service.DashboardWorkbenchService;
import com.olderadmin.service.DashboardOverviewService;
import org.springframework.web.bind.annotation.RequestParam;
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
    private final DashboardWorkbenchService dashboardWorkbenchService;
    private final DashboardOverviewService dashboardOverviewService;

    public DashboardController(AdminUserRepository adminUserRepository,
                               VenueRepository venueRepository,
                               ReservationRepository reservationRepository,
                               CertificateApplicationRepository certificateApplicationRepository,
                               DashboardWorkbenchService dashboardWorkbenchService,
                               DashboardOverviewService dashboardOverviewService) {
        this.adminUserRepository = adminUserRepository;
        this.venueRepository = venueRepository;
        this.reservationRepository = reservationRepository;
        this.certificateApplicationRepository = certificateApplicationRepository;
        this.dashboardWorkbenchService = dashboardWorkbenchService;
        this.dashboardOverviewService = dashboardOverviewService;
    }

    @GetMapping("/workbench")
    public ApiResponse<DashboardWorkbenchService.WorkbenchOverview> workbench() {
        return ApiResponse.ok(dashboardWorkbenchService.overview());
    }

    @GetMapping("/overview")
    public ApiResponse<DashboardOverviewService.OverviewResponse> overview(@RequestParam(value = "buildingId", required = false) Long buildingId,
                                                                            @RequestParam(value = "status", required = false) String status) {
        return ApiResponse.ok(dashboardOverviewService.overview(buildingId, status));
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
