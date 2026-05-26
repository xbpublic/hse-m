package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.Banner;
import com.olderadmin.model.CertificateApplication;
import com.olderadmin.model.Notification;
import com.olderadmin.model.NotificationArchiveRecord;
import com.olderadmin.model.NotificationReadRecord;
import com.olderadmin.model.Reservation;
import com.olderadmin.model.UserAccount;
import com.olderadmin.model.Venue;
import com.olderadmin.repository.BannerRepository;
import com.olderadmin.repository.CertificateApplicationRepository;
import com.olderadmin.repository.NotificationArchiveRecordRepository;
import com.olderadmin.repository.NotificationRepository;
import com.olderadmin.repository.NotificationReadRecordRepository;
import com.olderadmin.repository.ReservationRepository;
import com.olderadmin.repository.UserAccountRepository;
import com.olderadmin.repository.VenueRepository;
import com.olderadmin.service.ElderReviewHistoryService;
import com.olderadmin.service.OperationLogService;
import com.olderadmin.service.UserAccountAccessService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserPortalController {

    private final UserAccountAccessService userAccountAccessService;
    private final BannerRepository bannerRepository;
    private final ReservationRepository reservationRepository;
    private final VenueRepository venueRepository;
    private final CertificateApplicationRepository certificateApplicationRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationArchiveRecordRepository notificationArchiveRecordRepository;
    private final NotificationReadRecordRepository notificationReadRecordRepository;
    private final UserAccountRepository userAccountRepository;
    private final ElderReviewHistoryService elderReviewHistoryService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping("/profile")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<UserProfileResponse> profile() {
        UserAccount account = userAccountAccessService.currentAccount();
        return ApiResponse.ok(UserProfileResponse.from(account));
    }

    @PutMapping("/profile")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<UserProfileResponse> updateProfile(@RequestBody UserProfileUpdateRequest request, HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        if (request.getRealName() == null || request.getRealName().isBlank()) {
            throw new BizException("姓名不能为空");
        }
        account.setRealName(request.getRealName());
        account.setDisplayName(request.getDisplayName() == null || request.getDisplayName().isBlank() ? request.getRealName() : request.getDisplayName());
        if (request.getMobile() != null && !request.getMobile().isBlank()) {
            account.setMobile(request.getMobile());
        }
        if (request.getGender() != null && !request.getGender().isBlank()) {
            account.setGender(request.getGender());
        }
        if (request.getBirthDate() != null) {
            account.setBirthDate(request.getBirthDate());
        }
        if (request.getFormerUnit() != null && !request.getFormerUnit().isBlank()) {
            account.setFormerUnit(request.getFormerUnit());
        }
        if (request.getRankLevel() != null && !request.getRankLevel().isBlank()) {
            account.setRankLevel(request.getRankLevel());
        }
        account.setIdCardNo(request.getIdCardNo());
        account.setIdCardFrontUrl(request.getIdCardFrontUrl());
        account.setIdCardBackUrl(request.getIdCardBackUrl());
        UserAccount saved = userAccountRepository.save(account);
        logUserPortalAction(saved, "更新个人资料", "profile", null,
                "verifyStatus=" + saved.getVerifyStatus() + ";mobile=" + maskMobile(saved.getMobile()), httpServletRequest);
        return ApiResponse.ok(UserProfileResponse.from(saved));
    }

    @PostMapping("/profile/resubmit-review")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<UserProfileResponse> resubmitReview(@RequestBody(required = false) ResubmitReviewRequest request, HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        String fromVerifyStatus = account.getVerifyStatus();
        if (!"REJECTED".equals(account.getVerifyStatus())) {
            throw new BizException("当前状态无需重新提交审核");
        }
        account.setVerifyStatus("PENDING");
        account.setReviewedBy(null);
        account.setReviewedAt(null);
        account.setReviewRemark(request == null ? null : request.getRemark());
        UserAccount saved = userAccountRepository.save(account);
        elderReviewHistoryService.save(saved, "RESUBMIT", fromVerifyStatus, saved.getVerifyStatus(), saved.getAccountStatus(), saved.getAccountStatus(), saved.getRealName(), request == null ? "用户重新提交审核" : request.getRemark());
        logUserPortalAction(saved, "重新提交审核", "profile", request == null ? null : request.getRemark(),
                "fromVerifyStatus=" + fromVerifyStatus + ";toVerifyStatus=" + saved.getVerifyStatus(), httpServletRequest);
        return ApiResponse.ok(UserProfileResponse.from(saved));
    }

    @GetMapping("/access-context")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<Map<String, Object>> accessContext() {
        UserAccount account = userAccountAccessService.currentAccount();
        boolean canBiz = "ENABLED".equals(account.getAccountStatus()) && "APPROVED".equals(account.getVerifyStatus());
        return ApiResponse.ok(Map.of(
                "userType", account.getUserType(),
                "accountStatus", account.getAccountStatus(),
                "verifyStatus", account.getVerifyStatus(),
                "canReserve", canBiz,
                "canApplyCertificate", canBiz
        ));
    }

    @GetMapping("/banners")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<List<UserBannerResponse>> banners() {
        List<UserBannerResponse> records = bannerRepository.findAll().stream()
                .filter(item -> item.getStatus() != null && item.getStatus() == 1)
                .sorted(Comparator.comparing(Banner::getSortNo).thenComparing(Banner::getId, Comparator.reverseOrder()))
                .map(UserBannerResponse::from)
                .toList();
        return ApiResponse.ok(records);
    }

    @PostMapping("/reservations")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<Reservation> submitReservation(@RequestBody UserReservationRequest request, HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        userAccountAccessService.ensureVerifiedForBusiness(account);

        Reservation reservation = new Reservation();
        reservation.setUserId(account.getId());
        reservation.setVenueId(request.getVenueId());
        reservation.setActivityName(request.getActivityName());
        reservation.setStartTime(request.getStartTime());
        reservation.setEndTime(request.getEndTime());
        reservation.setParticipants(request.getParticipants() == null || request.getParticipants() <= 0 ? 1 : request.getParticipants());

        Venue venue = venueRepository.findById(reservation.getVenueId()).orElseThrow(() -> new BizException("场地不存在"));
        int approvedParticipants = reservationRepository.findByVenueIdAndActivityNameAndStartTimeAndEndTime(
                        reservation.getVenueId(), reservation.getActivityName(), reservation.getStartTime(), reservation.getEndTime())
                .stream()
                .filter(item -> "APPROVED".equals(item.getStatus()))
                .map(Reservation::getParticipants)
                .filter(v -> v != null)
                .reduce(0, Integer::sum);
        int projected = approvedParticipants + reservation.getParticipants();
        if (projected <= venue.getCapacity()) {
            reservation.setStatus("APPROVED");
            reservation.setRejectReason(null);
        } else {
            reservation.setStatus("REJECTED");
            reservation.setRejectReason("活动名额已满，系统自动驳回");
        }
        Reservation saved = reservationRepository.save(reservation);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(account.getRealName(), "用户端预约", "提交预约", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(request.getActivityName() + "(" + saved.getId() + ")", "userPortal", saved.getRejectReason(),
                        "status=" + saved.getStatus() + ";venueId=" + saved.getVenueId() + ";participants=" + saved.getParticipants()));
        return ApiResponse.ok(saved);
    }

    @GetMapping("/reservations")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<List<Reservation>> myReservations() {
        UserAccount account = userAccountAccessService.currentAccount();
        return ApiResponse.ok(reservationRepository.findByUserIdOrderByCreatedAtDesc(account.getId()));
    }

    @PostMapping("/certificates")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<CertificateApplication> submitCertificate(@RequestBody UserCertificateRequest request, HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        userAccountAccessService.ensureVerifiedForBusiness(account);

        CertificateApplication app = new CertificateApplication();
        app.setUserId(account.getId());
        app.setCertificateTypeId(request.getCertificateTypeId());
        app.setApplyContent(request.getApplyContent());
        app.setMaterials(request.getMaterials());
        app.setStatus("PENDING");
        app.setReviewTime(null);
        CertificateApplication saved = certificateApplicationRepository.save(app);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(account.getRealName(), "用户端证件", "提交证件申请", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(account.getRealName() + "(" + saved.getId() + ")", "userPortal", null,
                        "status=" + saved.getStatus() + ";typeId=" + saved.getCertificateTypeId()));
        return ApiResponse.ok(saved);
    }

    @GetMapping("/certificates")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<List<CertificateApplication>> myCertificates() {
        UserAccount account = userAccountAccessService.currentAccount();
        return ApiResponse.ok(certificateApplicationRepository.findByUserIdOrderByCreatedAtDesc(account.getId()));
    }

    @GetMapping("/notifications")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<NotificationPageResponse> myNotifications(@RequestParam(defaultValue = "1") int page,
                                                                 @RequestParam(defaultValue = "10") int size,
                                                                 @RequestParam(defaultValue = "") String status,
                                                                 @RequestParam(defaultValue = "") String type,
                                                                 @RequestParam(defaultValue = "false") boolean archived) {
        UserAccount account = userAccountAccessService.currentAccount();
        List<Notification> mergedNotifications = resolveNotifications(account.getId());
        List<Long> ids = mergedNotifications.stream().map(Notification::getId).toList();
        Set<Long> readIds = new HashSet<>(notificationReadRecordRepository.findByUserIdAndNotificationIdIn(account.getId(), ids)
                .stream()
                .map(NotificationReadRecord::getNotificationId)
                .toList());
        Set<Long> archivedIds = new HashSet<>(notificationArchiveRecordRepository.findByUserIdAndNotificationIdIn(account.getId(), ids)
                .stream()
                .map(NotificationArchiveRecord::getNotificationId)
                .toList());
        long unreadCount = mergedNotifications.stream().filter(item -> !readIds.contains(item.getId()) && !archivedIds.contains(item.getId())).count();
        List<NotificationItemResponse> items = mergedNotifications.stream()
                .map(item -> NotificationItemResponse.from(item, readIds.contains(item.getId()), archivedIds.contains(item.getId())))
                .filter(item -> status.isBlank()
                        || "ALL".equalsIgnoreCase(status)
                        || ("READ".equalsIgnoreCase(status) && item.isRead())
                        || ("UNREAD".equalsIgnoreCase(status) && !item.isRead()))
                .filter(item -> type.isBlank() || type.equalsIgnoreCase(item.getType()))
                .filter(item -> item.isArchived() == archived)
                .toList();
        PageResponse<NotificationItemResponse> paged = paginate(items, page, size);
        return ApiResponse.ok(new NotificationPageResponse(paged, unreadCount));
    }

    @GetMapping("/notifications/unread-count")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<Map<String, Long>> unreadNotificationCount() {
        UserAccount account = userAccountAccessService.currentAccount();
        List<Notification> mergedNotifications = resolveNotifications(account.getId());
        Set<Long> readIds = new HashSet<>(notificationReadRecordRepository.findByUserIdAndNotificationIdIn(account.getId(), mergedNotifications.stream().map(Notification::getId).toList())
                .stream()
                .map(NotificationReadRecord::getNotificationId)
                .toList());
        Set<Long> archivedIds = new HashSet<>(notificationArchiveRecordRepository.findByUserIdAndNotificationIdIn(account.getId(), mergedNotifications.stream().map(Notification::getId).toList())
                .stream()
                .map(NotificationArchiveRecord::getNotificationId)
                .toList());
        long unreadCount = mergedNotifications.stream().filter(item -> !readIds.contains(item.getId()) && !archivedIds.contains(item.getId())).count();
        return ApiResponse.ok(Map.of("unreadCount", unreadCount));
    }

    @PostMapping("/notifications/{id}/read")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<Void> markNotificationRead(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        Notification notification = resolveNotifications(account.getId()).stream()
                .filter(item -> item.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new BizException("通知不存在或无权访问"));
        saveReadRecord(account.getId(), notification.getId());
        logNotificationAction(account, notification, "标记通知已读", httpServletRequest);
        return ApiResponse.ok("已标记已读", null);
    }

    @PostMapping("/notifications/read-all")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<Map<String, Integer>> markAllNotificationsRead(HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        List<Notification> mergedNotifications = resolveNotifications(account.getId());
        Set<Long> existing = new HashSet<>(notificationReadRecordRepository.findByUserIdAndNotificationIdIn(account.getId(), mergedNotifications.stream().map(Notification::getId).toList())
                .stream()
                .map(NotificationReadRecord::getNotificationId)
                .toList());
        int created = 0;
        for (Notification notification : mergedNotifications) {
            if (existing.contains(notification.getId())) {
                continue;
            }
            saveReadRecord(account.getId(), notification.getId());
            created++;
        }
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(account.getRealName(), "用户端消息", "全部标记已读", "SUCCESS", sourceInfo,
                operationLogService.buildDetail("notifications", "userPortal", null, "readCount=" + created));
        return ApiResponse.ok(Map.of("readCount", created));
    }

    @PostMapping("/notifications/{id}/archive")
    @PreAuthorize("hasRole('ELDER')")
    public ApiResponse<Void> archiveNotification(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        UserAccount account = userAccountAccessService.currentAccount();
        Notification notification = resolveNotifications(account.getId()).stream()
                .filter(item -> item.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new BizException("通知不存在或无权访问"));
        saveArchiveRecord(account.getId(), notification.getId());
        logNotificationAction(account, notification, "归档通知", httpServletRequest);
        return ApiResponse.ok("已归档", null);
    }

    private void logUserPortalAction(UserAccount account,
                                     String action,
                                     String source,
                                     String reason,
                                     String extra,
                                     HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(account.getRealName(), "用户端资料", action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(account.getRealName() + "(" + account.getId() + ")", source, reason, extra));
    }

    private void logNotificationAction(UserAccount account,
                                       Notification notification,
                                       String action,
                                       HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(account.getRealName(), "用户端消息", action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(notification.getTitle() + "(" + notification.getId() + ")", "userPortal", null, "type=" + notification.getType()));
    }

    private String maskMobile(String mobile) {
        if (mobile == null || mobile.isBlank() || mobile.length() < 7) {
            return mobile;
        }
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }

    private List<Notification> resolveNotifications(Long userId) {
        List<Notification> targeted = notificationRepository.findByTargetTypeAndTargetIdOrderByPublishTimeDesc("USER", userId);
        List<Notification> elders = notificationRepository.findByTargetTypeOrderByPublishTimeDesc("ELDER");
        List<Notification> all = notificationRepository.findByTargetTypeOrderByPublishTimeDesc("ALL");
        Map<Long, Notification> merged = new LinkedHashMap<>();
        java.util.stream.Stream.of(targeted, elders, all)
                .flatMap(List::stream)
                .sorted(Comparator.comparing(Notification::getPublishTime, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .forEach(item -> merged.putIfAbsent(item.getId(), item));
        return merged.values().stream().toList();
    }

    private void saveReadRecord(Long userId, Long notificationId) {
        if (notificationReadRecordRepository.findByUserIdAndNotificationId(userId, notificationId).isPresent()) {
            return;
        }
        NotificationReadRecord record = new NotificationReadRecord();
        record.setUserId(userId);
        record.setNotificationId(notificationId);
        record.setReadAt(LocalDateTime.now());
        notificationReadRecordRepository.save(record);
    }

    private void saveArchiveRecord(Long userId, Long notificationId) {
        if (notificationArchiveRecordRepository.findByUserIdAndNotificationId(userId, notificationId).isPresent()) {
            return;
        }
        NotificationArchiveRecord record = new NotificationArchiveRecord();
        record.setUserId(userId);
        record.setNotificationId(notificationId);
        record.setArchivedAt(LocalDateTime.now());
        notificationArchiveRecordRepository.save(record);
    }

    private <T> PageResponse<T> paginate(List<T> source, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.max(size, 1);
        int fromIndex = Math.max((safePage - 1) * safeSize, 0);
        int toIndex = Math.min(fromIndex + safeSize, source.size());
        List<T> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<T>builder().records(records).total(source.size()).page(safePage).size(safeSize).build();
    }

    @Data
    public static class UserReservationRequest {
        private Long venueId;
        private String activityName;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private Integer participants;
    }

    @Data
    public static class UserCertificateRequest {
        private Long certificateTypeId;
        private String applyContent;
        private String materials;
    }

    @Data
    public static class UserBannerResponse {
        private Long id;
        private String title;
        private String imageUrl;
        private String linkUrl;
        private String description;
        private Integer sortNo;

        public static UserBannerResponse from(Banner banner) {
            UserBannerResponse response = new UserBannerResponse();
            response.setId(banner.getId());
            response.setTitle(banner.getTitle());
            response.setImageUrl(banner.getImageUrl());
            response.setLinkUrl(banner.getLinkUrl());
            response.setDescription(banner.getDescription());
            response.setSortNo(banner.getSortNo());
            return response;
        }
    }

    @Data
    public static class UserProfileUpdateRequest {
        private String displayName;
        private String realName;
        private String mobile;
        private String gender;
        private java.time.LocalDate birthDate;
        private String formerUnit;
        private String rankLevel;
        private String idCardNo;
        private String idCardFrontUrl;
        private String idCardBackUrl;
    }

    @Data
    public static class UserProfileResponse {
        private Long id;
        private String userType;
        private String displayName;
        private String realName;
        private String mobile;
        private String gender;
        private java.time.LocalDate birthDate;
        private String formerUnit;
        private String rankLevel;
        private String verifyStatus;
        private String accountStatus;
        private String reviewedBy;
        private String reviewRemark;
        private LocalDateTime reviewedAt;
        private String idCardNo;
        private String idCardFrontUrl;
        private String idCardBackUrl;
        private boolean reservedIdCardFrontUploaded;
        private boolean reservedIdCardBackUploaded;

        public static UserProfileResponse from(UserAccount account) {
            UserProfileResponse response = new UserProfileResponse();
            response.setId(account.getId());
            response.setUserType(account.getUserType());
            response.setDisplayName(account.getDisplayName());
            response.setRealName(account.getRealName());
            response.setMobile(account.getMobile());
            response.setGender(account.getGender());
            response.setBirthDate(account.getBirthDate());
            response.setFormerUnit(account.getFormerUnit());
            response.setRankLevel(account.getRankLevel());
            response.setVerifyStatus(account.getVerifyStatus());
            response.setAccountStatus(account.getAccountStatus());
            response.setReviewedBy(account.getReviewedBy());
            response.setReviewRemark(account.getReviewRemark());
            response.setReviewedAt(account.getReviewedAt());
            response.setIdCardNo(account.getIdCardNo());
            response.setIdCardFrontUrl(null);
            response.setIdCardBackUrl(null);
            response.setReservedIdCardFrontUploaded(account.getIdCardFrontUrl() != null && !account.getIdCardFrontUrl().isBlank());
            response.setReservedIdCardBackUploaded(account.getIdCardBackUrl() != null && !account.getIdCardBackUrl().isBlank());
            return response;
        }
    }

    @Data
    public static class ResubmitReviewRequest {
        private String remark;
    }

    @Data
    public static class NotificationItemResponse {
        private Long id;
        private String title;
        private String content;
        private String type;
        private String targetType;
        private Long targetId;
        private LocalDateTime publishTime;
        private boolean read;
        private boolean archived;

        public static NotificationItemResponse from(Notification notification, boolean read, boolean archived) {
            NotificationItemResponse response = new NotificationItemResponse();
            response.setId(notification.getId());
            response.setTitle(notification.getTitle());
            response.setContent(notification.getContent());
            response.setType(notification.getType());
            response.setTargetType(notification.getTargetType());
            response.setTargetId(notification.getTargetId());
            response.setPublishTime(notification.getPublishTime());
            response.setRead(read);
            response.setArchived(archived);
            return response;
        }
    }

    @Data
    public static class NotificationPageResponse {
        private PageResponse<NotificationItemResponse> pageData;
        private long unreadCount;

        public NotificationPageResponse(PageResponse<NotificationItemResponse> pageData, long unreadCount) {
            this.pageData = pageData;
            this.unreadCount = unreadCount;
        }
    }
}
