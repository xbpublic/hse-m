package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ElderReviewHistory;
import com.olderadmin.model.UserAccount;
import com.olderadmin.repository.UserAccountRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.security.UserPrincipal;
import com.olderadmin.service.ElderReviewHistoryService;
import com.olderadmin.service.OperationLogService;
import com.olderadmin.service.PermissionService;
import com.olderadmin.service.QrCodeTicketService;
import com.olderadmin.service.UserAccountAccessService;
import com.olderadmin.util.CsvExportUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.StringJoiner;

@RestController
@RequestMapping("/api/admin/elder-users")
@RequiredArgsConstructor
public class ElderUserAdminController {

    private final UserAccountRepository userAccountRepository;
    private final OperationLogService operationLogService;
    private final ElderReviewHistoryService elderReviewHistoryService;
    private final PermissionService permissionService;
    private final QrCodeTicketService qrCodeTicketService;
    private final UserAccountAccessService userAccountAccessService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<ElderUserView>> list(@RequestParam(defaultValue = "") String keyword,
                                                         @RequestParam(defaultValue = "") String verifyStatus,
                                                         @RequestParam(defaultValue = "") String accountStatus,
                                                         @RequestParam(defaultValue = "") String gender,
                                                         @RequestParam(defaultValue = "") String formerUnit,
                                                         @RequestParam(defaultValue = "") String rankLevel,
                                                         @RequestParam(defaultValue = "") String reviewedBy,
                                                         @RequestParam(defaultValue = "") String submittedStart,
                                                         @RequestParam(defaultValue = "") String submittedEnd,
                                                         @RequestParam(defaultValue = "1") int page,
                                                         @RequestParam(defaultValue = "10") int size) {
        List<UserAccount> filtered = filterElderUsers(keyword, verifyStatus, accountStatus, gender, formerUnit, rankLevel, reviewedBy, submittedStart, submittedEnd);
        return ApiResponse.ok(paginateViews(filtered, page, size));
    }

    @GetMapping("/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "") String keyword,
                                         @RequestParam(defaultValue = "") String verifyStatus,
                                         @RequestParam(defaultValue = "") String accountStatus,
                                         @RequestParam(defaultValue = "") String gender,
                                         @RequestParam(defaultValue = "") String formerUnit,
                                         @RequestParam(defaultValue = "") String rankLevel,
                                         @RequestParam(defaultValue = "") String reviewedBy,
                                         @RequestParam(defaultValue = "") String submittedStart,
                                         @RequestParam(defaultValue = "") String submittedEnd,
                                         HttpServletRequest httpServletRequest) {
        List<UserAccount> rows = filterElderUsers(keyword, verifyStatus, accountStatus, gender, formerUnit, rankLevel, reviewedBy, submittedStart, submittedEnd);
        StringBuilder csv = new StringBuilder();
        csv.append("ID,姓名,手机号,性别,原单位,职级,审核状态,账号状态,审核人,审核时间,审核意见,提交时间\n");
        for (UserAccount item : rows) {
            csv.append(csvCell(item.getId()))
                    .append(',').append(csvCell(item.getRealName()))
                    .append(',').append(csvCell(item.getMobile()))
                    .append(',').append(csvCell(item.getGender()))
                    .append(',').append(csvCell(item.getFormerUnit()))
                    .append(',').append(csvCell(item.getRankLevel()))
                    .append(',').append(csvCell(item.getVerifyStatus()))
                    .append(',').append(csvCell(item.getAccountStatus()))
                    .append(',').append(csvCell(item.getReviewedBy()))
                    .append(',').append(csvCell(formatDateTime(item.getReviewedAt())))
                    .append(',').append(csvCell(item.getReviewRemark()))
                    .append(',').append(csvCell(formatDateTime(item.getCreatedAt())))
                    .append('\n');
        }
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        UserPrincipal principal = SecurityUtils.currentUser();
        String operator = principal == null ? "UNKNOWN" : principal.getRealName();
        String extra = buildExportFilters(keyword, verifyStatus, accountStatus, gender, formerUnit, rankLevel, reviewedBy, submittedStart, submittedEnd);
        operationLogService.save(operator, "老干部用户", "导出老干部审核", "SUCCESS", sourceInfo,
                operationLogService.buildDetail("elderUsers", "export", null, extra));
        return CsvExportUtil.csvResponse("elder-users-review", csv.toString());
    }

    private String buildExportFilters(String keyword,
                                      String verifyStatus,
                                      String accountStatus,
                                      String gender,
                                      String formerUnit,
                                      String rankLevel,
                                      String reviewedBy,
                                      String submittedStart,
                                      String submittedEnd) {
        List<String> filters = new java.util.ArrayList<>();
        addFilter(filters, "keyword", maskPhone(keyword));
        addFilter(filters, "verifyStatus", verifyStatus);
        addFilter(filters, "accountStatus", accountStatus);
        addFilter(filters, "gender", gender);
        addFilter(filters, "formerUnit", formerUnit);
        addFilter(filters, "rankLevel", rankLevel);
        addFilter(filters, "reviewedBy", reviewedBy);
        addFilter(filters, "submittedStart", submittedStart);
        addFilter(filters, "submittedEnd", submittedEnd);
        return filters.isEmpty() ? "filters=none" : String.join(";", filters);
    }

    private void addFilter(List<String> filters, String key, String value) {
        if (value != null && !value.isBlank()) {
            filters.add(key + "=" + value.trim());
        }
    }

    private String maskPhone(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        String digits = value.trim();
        if (!digits.matches("\\d{7,}")) {
            return digits;
        }
        return digits.substring(0, 3) + "****" + digits.substring(digits.length() - 4);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ElderUserView> detail(@PathVariable Long id) {
        UserAccount user = userAccountRepository.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        if (!"ELDER".equals(user.getUserType())) {
            throw new BizException("仅支持查看老干部用户");
        }
        return ApiResponse.ok(ElderUserView.from(user));
    }

    @GetMapping("/{id}/review-history")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<ElderReviewHistoryView>> reviewHistory(@PathVariable Long id) {
        UserAccount user = userAccountRepository.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        if (!"ELDER".equals(user.getUserType())) {
            throw new BizException("仅支持查看老干部用户");
        }
        return ApiResponse.ok(elderReviewHistoryService.listByUserId(id).stream().map(ElderReviewHistoryView::from).toList());
    }

    @GetMapping("/{id}/mobile")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<MobileViewResponse> revealMobile(@PathVariable Long id,
                                                        @RequestParam(defaultValue = "detail") String source,
                                                        HttpServletRequest httpServletRequest) {
        UserAccount user = userAccountRepository.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        if (!"ELDER".equals(user.getUserType())) {
            throw new BizException("仅支持查看老干部用户");
        }
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        UserPrincipal principal = SecurityUtils.currentUser();
        String operator = principal == null ? "UNKNOWN" : principal.getRealName();
        String roleCode = principal == null ? null : principal.getRoleCode();
        String target = user.getRealName() + "(" + user.getId() + ")";
        if (roleCode == null || !permissionService.hasPermission(roleCode, "ELDER_USER_MOBILE_VIEW")) {
            operationLogService.save(operator, "老干部审核", "查看完整手机号", "DENIED", sourceInfo,
                    operationLogService.buildDetail(target, source, "无权限查看完整手机号", null));
            throw new AccessDeniedException("无权限查看完整手机号");
        }
        operationLogService.save(operator, "老干部审核", "查看完整手机号", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(target, source, null, null));
        return ApiResponse.ok(new MobileViewResponse(user.getMobile()));
    }

    @GetMapping("/{id}/identity-info")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<IdentityInfoResponse> revealIdentityInfo(@PathVariable Long id,
                                                                @RequestParam(defaultValue = "detail") String source,
                                                                HttpServletRequest httpServletRequest) {
        UserAccount user = userAccountRepository.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        if (!"ELDER".equals(user.getUserType())) {
            throw new BizException("仅支持查看老干部用户");
        }
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        UserPrincipal principal = SecurityUtils.currentUser();
        String operator = principal == null ? "UNKNOWN" : principal.getRealName();
        String roleCode = principal == null ? null : principal.getRoleCode();
        String target = user.getRealName() + "(" + user.getId() + ")";
        if (roleCode == null || !permissionService.hasPermission(roleCode, "ELDER_USER_IDCARD_VIEW")) {
            operationLogService.save(operator, "老干部审核", "查看身份证信息", "DENIED", sourceInfo,
                    operationLogService.buildDetail(target, source, "无权限查看身份证信息", null));
            throw new AccessDeniedException("无权限查看身份证信息");
        }
        operationLogService.save(operator, "老干部审核", "查看身份证信息", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(target, source, null, null));
        return ApiResponse.ok(new IdentityInfoResponse(user.getIdCardNo(), user.getIdCardFrontUrl(), user.getIdCardBackUrl()));
    }

    @GetMapping("/{id}/identity-code")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<QrCodeTicketService.IdentityCodeView> identityCode(@PathVariable Long id,
                                                                          @RequestParam(defaultValue = "detail") String source,
                                                                          HttpServletRequest httpServletRequest) {
        UserAccount user = userAccountRepository.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        if (!"ELDER".equals(user.getUserType())) {
            throw new BizException("仅支持查看老干部用户");
        }
        userAccountAccessService.ensureVerifiedForBusiness(user);
        QrCodeTicketService.IdentityCodeView result = qrCodeTicketService.getOrCreateIdentityCode(user);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        UserPrincipal principal = SecurityUtils.currentUser();
        String operator = principal == null ? "UNKNOWN" : principal.getRealName();
        operationLogService.save(operator, "老干部审核", "准备身份码", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(user.getRealName() + "(" + user.getId() + ")", source, null,
                        "ticketNo=" + result.getTicketNo() + ";reused=" + result.isReused()));
        return ApiResponse.ok(result);
    }

    @PatchMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserAccount> approve(@PathVariable Long id,
                                            @RequestBody(required = false) ReviewRequest request,
                                            HttpServletRequest httpServletRequest) {
        UserAccount user = userAccountRepository.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        if (!"ELDER".equals(user.getUserType())) {
            throw new BizException("仅支持审核老干部用户");
        }
        UserPrincipal principal = SecurityUtils.currentUser();
        String fromVerifyStatus = user.getVerifyStatus();
        String fromAccountStatus = user.getAccountStatus();
        user.setVerifyStatus("APPROVED");
        user.setAccountStatus("ENABLED");
        user.setReviewedBy(principal.getRealName());
        user.setReviewedAt(LocalDateTime.now());
        user.setReviewRemark(request == null ? null : request.getReason());
        UserAccount saved = userAccountRepository.save(user);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        elderReviewHistoryService.save(saved, "APPROVE", fromVerifyStatus, saved.getVerifyStatus(), fromAccountStatus, saved.getAccountStatus(), principal.getRealName(), request == null ? null : request.getReason());
        operationLogService.save(principal.getRealName(), "老干部用户", "审核通过", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getRealName() + "(" + saved.getId() + ")", "detail", request == null ? null : request.getReason(), null));
        return ApiResponse.ok(saved);
    }

    @PatchMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserAccount> reject(@PathVariable Long id,
                                           @RequestBody ReviewRequest request,
                                           HttpServletRequest httpServletRequest) {
        UserAccount user = userAccountRepository.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        if (!"ELDER".equals(user.getUserType())) {
            throw new BizException("仅支持审核老干部用户");
        }
        UserPrincipal principal = SecurityUtils.currentUser();
        String fromVerifyStatus = user.getVerifyStatus();
        String fromAccountStatus = user.getAccountStatus();
        user.setVerifyStatus("REJECTED");
        user.setReviewedBy(principal.getRealName());
        user.setReviewedAt(LocalDateTime.now());
        user.setReviewRemark(request.getReason());
        UserAccount saved = userAccountRepository.save(user);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        elderReviewHistoryService.save(saved, "REJECT", fromVerifyStatus, saved.getVerifyStatus(), fromAccountStatus, saved.getAccountStatus(), principal.getRealName(), request.getReason());
        operationLogService.save(principal.getRealName(), "老干部用户", "审核驳回", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getRealName() + "(" + saved.getId() + ")", "detail", request.getReason(), null));
        return ApiResponse.ok("已驳回：" + (request.getReason() == null ? "" : request.getReason()), saved);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserAccount> changeStatus(@PathVariable Long id,
                                                 @RequestBody StatusRequest request,
                                                 HttpServletRequest httpServletRequest) {
        UserAccount user = userAccountRepository.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        if (!"ELDER".equals(user.getUserType())) {
            throw new BizException("仅支持管理老干部用户");
        }
        UserPrincipal principal = SecurityUtils.currentUser();
        String fromAccountStatus = user.getAccountStatus();
        user.setAccountStatus(request.getAccountStatus());
        UserAccount saved = userAccountRepository.save(user);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        elderReviewHistoryService.save(saved, "STATUS_CHANGE", saved.getVerifyStatus(), saved.getVerifyStatus(), fromAccountStatus, saved.getAccountStatus(), principal.getRealName(), "账号状态调整");
        operationLogService.save(principal.getRealName(), "老干部用户", "变更账号状态", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getRealName() + "(" + saved.getId() + ")", "detail", null, "toAccountStatus=" + saved.getAccountStatus()));
        return ApiResponse.ok(saved);
    }

    @PostMapping("/batch-approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<BatchResult> batchApprove(@RequestBody BatchReviewRequest request,
                                                 HttpServletRequest httpServletRequest) {
        return ApiResponse.ok(processBatchReview(request, true, httpServletRequest));
    }

    @PostMapping("/batch-reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<BatchResult> batchReject(@RequestBody BatchReviewRequest request,
                                                HttpServletRequest httpServletRequest) {
        if (request.getReason() == null || request.getReason().isBlank()) {
            throw new BizException("批量驳回原因不能为空");
        }
        return ApiResponse.ok(processBatchReview(request, false, httpServletRequest));
    }

    private BatchResult processBatchReview(BatchReviewRequest request, boolean approve, HttpServletRequest httpServletRequest) {
        if (request.getIds() == null || request.getIds().isEmpty()) {
            throw new BizException("请至少选择一条待审核数据");
        }
        UserPrincipal principal = SecurityUtils.currentUser();
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        int successCount = 0;
        java.util.ArrayList<Long> skippedIds = new java.util.ArrayList<>();
        for (Long id : request.getIds()) {
            UserAccount user = userAccountRepository.findById(id).orElse(null);
            if (user == null || !"ELDER".equals(user.getUserType()) || !"PENDING".equals(user.getVerifyStatus())) {
                skippedIds.add(id);
                continue;
            }
            String fromVerifyStatus = user.getVerifyStatus();
            String fromAccountStatus = user.getAccountStatus();
            user.setReviewedBy(principal.getRealName());
            user.setReviewedAt(LocalDateTime.now());
            user.setReviewRemark(request.getReason());
            if (approve) {
                user.setVerifyStatus("APPROVED");
                user.setAccountStatus("ENABLED");
            } else {
                user.setVerifyStatus("REJECTED");
            }
            UserAccount saved = userAccountRepository.save(user);
            elderReviewHistoryService.save(saved, approve ? "APPROVE" : "REJECT", fromVerifyStatus, saved.getVerifyStatus(), fromAccountStatus, saved.getAccountStatus(), principal.getRealName(), request.getReason());
            successCount++;
        }
        String action = approve ? "批量审核通过" : "批量审核驳回";
        String detail = new StringJoiner("; ")
                .add("success=" + successCount)
                .add("skipped=" + skippedIds.size())
                .add("reason=" + (request.getReason() == null ? "" : request.getReason()))
                .toString();
        operationLogService.save(principal.getRealName(), "老干部用户", action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail("elderUsers", "list", request.getReason(), detail));
        return new BatchResult(successCount, skippedIds.size(), skippedIds);
    }

    private List<UserAccount> filterElderUsers(String keyword,
                                               String verifyStatus,
                                               String accountStatus,
                                               String gender,
                                               String formerUnit,
                                               String rankLevel,
                                               String reviewedBy,
                                               String submittedStart,
                                               String submittedEnd) {
        List<UserAccount> source = verifyStatus.isBlank()
                ? userAccountRepository.findByUserTypeOrderByCreatedAtDesc("ELDER")
                : userAccountRepository.findByUserTypeAndVerifyStatusOrderByCreatedAtDesc("ELDER", verifyStatus);
        LocalDateTime submittedStartTime = parseDateTimeStart(submittedStart);
        LocalDateTime submittedEndTime = parseDateTimeEnd(submittedEnd);
        return source.stream()
                .filter(item -> keyword.isBlank()
                        || contains(item.getRealName(), keyword)
                        || contains(item.getMobile(), keyword)
                        || contains(item.getDisplayName(), keyword)
                        || contains(item.getFormerUnit(), keyword)
                        || contains(item.getRankLevel(), keyword))
                .filter(item -> accountStatus.isBlank() || accountStatus.equalsIgnoreCase(item.getAccountStatus()))
                .filter(item -> gender.isBlank() || gender.equalsIgnoreCase(item.getGender()))
                .filter(item -> formerUnit.isBlank() || contains(item.getFormerUnit(), formerUnit))
                .filter(item -> rankLevel.isBlank() || contains(item.getRankLevel(), rankLevel))
                .filter(item -> reviewedBy.isBlank() || contains(item.getReviewedBy(), reviewedBy))
                .filter(item -> submittedStartTime == null || (item.getCreatedAt() != null && !item.getCreatedAt().isBefore(submittedStartTime)))
                .filter(item -> submittedEndTime == null || (item.getCreatedAt() != null && !item.getCreatedAt().isAfter(submittedEndTime)))
                .sorted(Comparator.comparing(UserAccount::getId).reversed())
                .toList();
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private LocalDateTime parseDateTimeStart(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return java.time.LocalDate.parse(value).atStartOfDay();
    }

    private LocalDateTime parseDateTimeEnd(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return java.time.LocalDate.parse(value).atTime(23, 59, 59);
    }

    private String csvCell(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        return '"' + text.replace("\"", "\"\"") + '"';
    }

    private String formatDateTime(LocalDateTime value) {
        return value == null ? "" : value.toString().replace('T', ' ');
    }

    private PageResponse<UserAccount> paginate(List<UserAccount> source, int page, int size) {
        int fromIndex = Math.max((page - 1) * size, 0);
        int toIndex = Math.min(fromIndex + size, source.size());
        List<UserAccount> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<UserAccount>builder().records(records).total(source.size()).page(page).size(size).build();
    }

    private PageResponse<ElderUserView> paginateViews(List<UserAccount> source, int page, int size) {
        PageResponse<UserAccount> base = paginate(source, page, size);
        return PageResponse.<ElderUserView>builder()
                .records(base.getRecords().stream().map(ElderUserView::from).toList())
                .total(base.getTotal())
                .page(base.getPage())
                .size(base.getSize())
                .build();
    }

    @Data
    public static class ReviewRequest {
        private String reason;
    }

    @Data
    public static class StatusRequest {
        private String accountStatus;
    }

    @Data
    public static class BatchReviewRequest {
        private List<Long> ids;
        private String reason;
    }

    @Data
    @RequiredArgsConstructor
    public static class BatchResult {
        private final int successCount;
        private final int skippedCount;
        private final List<Long> skippedIds;
    }

    @Data
    public static class MobileViewResponse {
        private final String mobile;
    }

    @Data
    public static class ElderUserView {
        private Long id;
        private String userType;
        private String displayName;
        private String realName;
        private String mobile;
        private String gender;
        private String formerUnit;
        private String rankLevel;
        private String verifyStatus;
        private String accountStatus;
        private String reviewedBy;
        private String reviewRemark;
        private LocalDateTime reviewedAt;
        private LocalDateTime createdAt;
        private String idCardNo;
        private String idCardFrontUrl;
        private String idCardBackUrl;

        public static ElderUserView from(UserAccount user) {
            ElderUserView view = new ElderUserView();
            view.setId(user.getId());
            view.setUserType(user.getUserType());
            view.setDisplayName(user.getDisplayName());
            view.setRealName(user.getRealName());
            view.setMobile(mask(user.getMobile()));
            view.setGender(user.getGender());
            view.setFormerUnit(user.getFormerUnit());
            view.setRankLevel(user.getRankLevel());
            view.setVerifyStatus(user.getVerifyStatus());
            view.setAccountStatus(user.getAccountStatus());
            view.setReviewedBy(user.getReviewedBy());
            view.setReviewRemark(user.getReviewRemark());
            view.setReviewedAt(user.getReviewedAt());
            view.setCreatedAt(user.getCreatedAt());
            view.setIdCardNo(maskIdCard(user.getIdCardNo()));
            view.setIdCardFrontUrl(maskUpload(user.getIdCardFrontUrl()));
            view.setIdCardBackUrl(maskUpload(user.getIdCardBackUrl()));
            return view;
        }

        private static String mask(String mobile) {
            if (mobile == null || mobile.length() < 7) {
                return mobile;
            }
            return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
        }

        private static String maskIdCard(String value) {
            if (value == null || value.isBlank()) {
                return value;
            }
            if (value.length() <= 8) {
                return "****";
            }
            return value.substring(0, 4) + "**********" + value.substring(value.length() - 4);
        }

        private static String maskUpload(String value) {
            if (value == null || value.isBlank()) {
                return value;
            }
            return "已上传，点击查看";
        }
    }

    @Data
    public static class ElderReviewHistoryView {
        private Long id;
        private String actionType;
        private String fromVerifyStatus;
        private String toVerifyStatus;
        private String fromAccountStatus;
        private String toAccountStatus;
        private String reviewedBy;
        private String reviewRemark;
        private String snapshotRealName;
        private String snapshotMobile;
        private String snapshotGender;
        private String snapshotFormerUnit;
        private String snapshotRankLevel;
        private LocalDateTime createdAt;

        public static ElderReviewHistoryView from(ElderReviewHistory history) {
            ElderReviewHistoryView view = new ElderReviewHistoryView();
            view.setId(history.getId());
            view.setActionType(history.getActionType());
            view.setFromVerifyStatus(history.getFromVerifyStatus());
            view.setToVerifyStatus(history.getToVerifyStatus());
            view.setFromAccountStatus(history.getFromAccountStatus());
            view.setToAccountStatus(history.getToAccountStatus());
            view.setReviewedBy(history.getReviewedBy());
            view.setReviewRemark(history.getReviewRemark());
            view.setSnapshotRealName(history.getSnapshotRealName());
            view.setSnapshotMobile(ElderUserView.mask(history.getSnapshotMobile()));
            view.setSnapshotGender(history.getSnapshotGender());
            view.setSnapshotFormerUnit(history.getSnapshotFormerUnit());
            view.setSnapshotRankLevel(history.getSnapshotRankLevel());
            view.setCreatedAt(history.getCreatedAt());
            return view;
        }
    }

    @Data
    @RequiredArgsConstructor
    public static class IdentityInfoResponse {
        private final String idCardNo;
        private final String idCardFrontUrl;
        private final String idCardBackUrl;
    }
}
