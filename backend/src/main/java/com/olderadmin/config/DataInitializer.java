package com.olderadmin.config;

import com.olderadmin.model.AdminUser;
import com.olderadmin.model.Banner;
import com.olderadmin.model.CertificateApplication;
import com.olderadmin.model.CertificateRule;
import com.olderadmin.model.CertificateType;
import com.olderadmin.model.DataDictionary;
import com.olderadmin.model.Department;
import com.olderadmin.model.AuthPolicy;
import com.olderadmin.model.ActivityTimetableSlot;
import com.olderadmin.model.ActivityTimetableTemplate;
import com.olderadmin.model.MenuConfig;
import com.olderadmin.model.Notification;
import com.olderadmin.model.Position;
import com.olderadmin.model.Reservation;
import com.olderadmin.model.ReservationRule;
import com.olderadmin.model.UserAccount;
import com.olderadmin.model.UserAuthBinding;
import com.olderadmin.model.Permission;
import com.olderadmin.model.RolePermission;
import com.olderadmin.model.Venue;
import com.olderadmin.repository.AdminUserRepository;
import com.olderadmin.repository.AuthPolicyRepository;
import com.olderadmin.repository.ActivityTimetableSlotRepository;
import com.olderadmin.repository.ActivityTimetableTemplateRepository;
import com.olderadmin.repository.BannerRepository;
import com.olderadmin.repository.CertificateApplicationRepository;
import com.olderadmin.repository.CertificateRuleRepository;
import com.olderadmin.repository.CertificateTypeRepository;
import com.olderadmin.repository.DataDictionaryRepository;
import com.olderadmin.repository.DepartmentRepository;
import com.olderadmin.repository.MenuConfigRepository;
import com.olderadmin.repository.NotificationRepository;
import com.olderadmin.repository.PositionRepository;
import com.olderadmin.repository.ReservationRepository;
import com.olderadmin.repository.ReservationRuleRepository;
import com.olderadmin.repository.UserAccountRepository;
import com.olderadmin.repository.UserAuthBindingRepository;
import com.olderadmin.repository.VenueRepository;
import com.olderadmin.repository.PermissionRepository;
import com.olderadmin.repository.RolePermissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final AdminUserRepository adminUserRepository;
    private final VenueRepository venueRepository;
    private final ActivityTimetableTemplateRepository activityTimetableTemplateRepository;
    private final ActivityTimetableSlotRepository activityTimetableSlotRepository;
    private final CertificateTypeRepository certificateTypeRepository;
    private final DataDictionaryRepository dataDictionaryRepository;
    private final AuthPolicyRepository authPolicyRepository;
    private final DepartmentRepository departmentRepository;
    private final PositionRepository positionRepository;
    private final MenuConfigRepository menuConfigRepository;
    private final BannerRepository bannerRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserAuthBindingRepository userAuthBindingRepository;
    private final PermissionRepository permissionRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final ReservationRuleRepository reservationRuleRepository;
    private final CertificateRuleRepository certificateRuleRepository;
    private final ReservationRepository reservationRepository;
    private final CertificateApplicationRepository certificateApplicationRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppBootstrapProperties appBootstrapProperties;

    @Override
    public void run(String... args) {
        if (!appBootstrapProperties.isSeedDemoData()) {
            return;
        }
        if (adminUserRepository.findByUsername("admin").isEmpty()) {
            AdminUser user = new AdminUser();
            user.setUsername("admin");
            user.setPassword(passwordEncoder.encode("Admin@123456"));
            user.setRealName("系统管理员");
            user.setRoleCode("ADMIN");
            user.setPhone("13800000000");
            adminUserRepository.save(user);
        }

        if (adminUserRepository.findByUsername("auditor").isEmpty()) {
            AdminUser user = new AdminUser();
            user.setUsername("auditor");
            user.setPassword(passwordEncoder.encode("Admin@123456"));
            user.setRealName("审核专员");
            user.setRoleCode("AUDITOR");
            user.setPhone("13800000001");
            adminUserRepository.save(user);
        }

        if (adminUserRepository.findByUsername("operator").isEmpty()) {
            AdminUser user = new AdminUser();
            user.setUsername("operator");
            user.setPassword(passwordEncoder.encode("Admin@123456"));
            user.setRealName("运营专员");
            user.setRoleCode("OPERATOR");
            user.setPhone("13800000002");
            adminUserRepository.save(user);
        }

        syncAdminUsersToUnifiedAccount();

        ensureAdminAuthPolicy();
        if (authPolicyRepository.findByScopeTypeAndScopeValue("USER_TYPE", "ELDER").isEmpty()) {
            createPolicy("USER_TYPE", "ELDER", 1, 1, 1, 0, 5, 15, 3, 180, 5);
        }
        if (authPolicyRepository.findByScopeTypeAndScopeValue("USER_TYPE", "DEFAULT").isEmpty()) {
            createPolicy("USER_TYPE", "DEFAULT", 1, 1, 1, 0, 5, 15, 3, 180, 5);
        }

        createDemoElderUserIfAbsent("elder01", "张桂兰", "13800010001");
        createDemoElderUserIfAbsent("elder02", "李建国", "13800010002");
        createDemoElderUserIfAbsent("elder03", "王淑珍", "13800010003");
        createDemoElderUserIfAbsent("elder04", "赵志强", "13800010004");
        createDemoElderUserIfAbsent("elder05", "孙美华", "13800010005");

        if (venueRepository.count() == 0) {
            Venue v1 = new Venue();
            v1.setName("多功能舞蹈厅");
            v1.setType("舞蹈");
            v1.setCapacity(80);
            v1.setLocation("A座2层");
            v1.setOpenTime("08:00");
            v1.setCloseTime("21:00");
            v1.setDescription("适用于舞蹈、形体课程和团体排练");
            venueRepository.save(v1);

            Venue v2 = new Venue();
            v2.setName("书画活动室");
            v2.setType("书画");
            v2.setCapacity(40);
            v2.setLocation("B座3层");
            v2.setOpenTime("09:00");
            v2.setCloseTime("18:00");
            v2.setDescription("书法、国画、小型文化活动");
            venueRepository.save(v2);
        }

        if (venueRepository.findAll().stream().noneMatch(item -> "银龄健康教室".equals(item.getName()))) {
            Venue v3 = new Venue();
            v3.setName("银龄健康教室");
            v3.setType("讲座");
            v3.setCapacity(30);
            v3.setLocation("C座1层");
            v3.setOpenTime("08:30");
            v3.setCloseTime("17:30");
            v3.setDescription("适用于健康课堂、智能设备教学与小班活动");
            venueRepository.save(v3);
        }

        if (venueRepository.findAll().stream().noneMatch(item -> "A座303活动室".equals(item.getName()))) {
            Venue v4 = new Venue();
            v4.setName("A座303活动室");
            v4.setType("绘画");
            v4.setCapacity(30);
            v4.setLocation("A座303");
            v4.setOpenTime("08:30");
            v4.setCloseTime("18:00");
            v4.setDescription("用于绘画、手工和小组文化活动");
            venueRepository.save(v4);
        }

        seedActivityTimetableTemplates();

        if (certificateTypeRepository.count() == 0) {
            CertificateType t = new CertificateType();
            t.setName("老干部活动证");
            t.setGuide("提交身份证明、近期照片，3个工作日内审核。");
            certificateTypeRepository.save(t);

            CertificateType t2 = new CertificateType();
            t2.setName("银龄课程参与证");
            t2.setGuide("提交社区证明与个人信息，5个工作日内完成核验。");
            certificateTypeRepository.save(t2);
        }

        if (reservationRepository.count() < 8) {
            List<AdminUser> users = adminUserRepository.findAll();
            List<Venue> venues = venueRepository.findAll();
            if (!users.isEmpty() && !venues.isEmpty()) {
                AdminUser user = users.get(0);
                Venue v1 = venues.get(0);
                Venue v2 = venues.size() > 1 ? venues.get(1) : venues.get(0);

                createReservation(user.getId(), v1.getId(), "太极晨练课", LocalDateTime.now().plusDays(1).withHour(9).withMinute(0), LocalDateTime.now().plusDays(1).withHour(11).withMinute(0), "APPROVED", 28);
                createReservation(user.getId(), v1.getId(), "红歌联唱排练", LocalDateTime.now().plusDays(2).withHour(14).withMinute(0), LocalDateTime.now().plusDays(2).withHour(16).withMinute(0), "PENDING", 35);
                createReservation(user.getId(), v2.getId(), "书法交流活动", LocalDateTime.now().plusDays(3).withHour(9).withMinute(30), LocalDateTime.now().plusDays(3).withHour(11).withMinute(0), "APPROVED", 18);
                createReservation(user.getId(), v2.getId(), "摄影作品分享", LocalDateTime.now().plusDays(4).withHour(15).withMinute(0), LocalDateTime.now().plusDays(4).withHour(17).withMinute(0), "REJECTED", 20);
                createReservation(user.getId(), v1.getId(), "健康讲座", LocalDateTime.now().plusDays(5).withHour(10).withMinute(0), LocalDateTime.now().plusDays(5).withHour(12).withMinute(0), "PENDING", 60);
            }
        }

        seedRealReservationSessions();
        seedBulkPendingReservationsForValidation();

        if (certificateApplicationRepository.count() < 6) {
            List<AdminUser> users = adminUserRepository.findAll();
            List<CertificateType> types = certificateTypeRepository.findAll();
            if (!users.isEmpty() && !types.isEmpty()) {
                createCertificate(users.get(0).getId(), types.get(0).getId(), "申请年度活动证换发", "身份证正反面;近期一寸照片", "APPROVED", null);
                createCertificate(users.get(0).getId(), types.get(0).getId(), "首次申请老干部活动证", "身份证明;社区证明", "PENDING", null);
                createCertificate(users.get(1).getId(), types.get(types.size() - 1).getId(), "申请课程参与证", "报名表;联系方式", "REJECTED", "材料照片不清晰，请重新提交");
                createCertificate(users.get(2).getId(), types.get(types.size() - 1).getId(), "补办课程参与证", "历史证件编号", "PENDING", null);
            }
        }

        if (notificationRepository.count() < 6) {
            createNotification("周末课程提醒", "本周六上午 9:00 开展健康管理专题课程，请按时参加。", "SYSTEM");
            createNotification("场地预约规则更新", "自下周起，场地预约需提前 2 天提交并完成审核。", "RESERVATION");
            createNotification("证件年审通知", "老干部活动证年审通道已开放，请于月底前办理。", "CERTIFICATE");
            createNotification("防诈骗宣传", "请勿向陌生链接提交个人信息，谨防电信诈骗。", "SYSTEM");
        }

        if (dataDictionaryRepository.count() == 0) {
            createDictionary("VENUE_TYPE", "DANCE", "舞蹈", "dance", 1, "舞蹈类场地");
            createDictionary("VENUE_TYPE", "PAINTING", "书画", "painting", 2, "书画类场地");
            createDictionary("CERT_STATUS", "PENDING", "待审核", "PENDING", 1, "证件申请待审核");
            createDictionary("CERT_STATUS", "APPROVED", "已通过", "APPROVED", 2, "证件申请审核通过");
            createDictionary("CERT_STATUS", "REJECTED", "已驳回", "REJECTED", 3, "证件申请驳回");
        }
        seedVenueTypeDictionaries();

        if (departmentRepository.count() == 0) {
            createDepartment("OFFICE", "综合办公室", "李主任", "13800001001", "负责统筹协调、发文与制度管理");
            createDepartment("SERVICE", "活动服务部", "王部长", "13800001002", "负责场地活动、课程安排与现场支持");
            createDepartment("AUDIT", "审核督导部", "周主管", "13800001003", "负责预约审核、证件审核与监督检查");
        }

        if (positionRepository.count() == 0 && departmentRepository.count() > 0) {
            Department office = departmentRepository.findByCode("OFFICE").orElse(null);
            Department service = departmentRepository.findByCode("SERVICE").orElse(null);
            Department audit = departmentRepository.findByCode("AUDIT").orElse(null);
            if (office != null) {
                createPosition("OFFICE_MANAGER", "办公室主任", office.getId(), "部门负责人", "统筹行政事务与制度管理");
            }
            if (service != null) {
                createPosition("EVENT_OPERATOR", "活动运营岗", service.getId(), "执行岗", "负责活动排期与场地联动");
            }
            if (audit != null) {
                createPosition("REVIEW_SPECIALIST", "审核专员", audit.getId(), "专业岗", "负责预约及证件业务审核");
            }
        }

        upsertMenu("/dashboard", "总览驾驶舱", "ADMIN,AUDITOR,OPERATOR", 1, 1, "首页总览");
        upsertMenu("/profile", "个人中心", "ADMIN,AUDITOR,OPERATOR", 2, 1, "当前登录用户个人资料");
        upsertMenu("/users", "用户与权限", "ADMIN,AUDITOR", 3, 1, "用户账号管理");
        upsertMenu("/elder-users", "老干部审核", "ADMIN", 4, 1, "老干部注册审核与资料核验");
        upsertMenu("/departments", "部门管理", "ADMIN,AUDITOR,OPERATOR", 4, 1, "部门组织管理");
        upsertMenu("/positions", "岗位管理", "ADMIN,AUDITOR,OPERATOR", 5, 1, "岗位配置");
        upsertMenu("/menus", "菜单管理", "ADMIN", 6, 1, "导航菜单配置");
        upsertMenu("/banners", "Banner管理", "ADMIN,AUDITOR,OPERATOR", 7, 1, "首页宣传位管理");
        upsertMenu("/venues", "场地管理", "ADMIN,AUDITOR,OPERATOR", 8, 1, "场地资源维护");
        upsertMenu("/activity-schedules", "活动编排", "ADMIN,AUDITOR,OPERATOR", 9, 1, "活动编排与周课表");
        upsertMenu("/reservations", "预约审核", "ADMIN,AUDITOR,OPERATOR", 9, 1, "预约申请管理");
        upsertMenu("/certificates", "证件办理", "ADMIN,AUDITOR,OPERATOR", 10, 1, "证件申请管理");
        upsertMenu("/notifications", "消息中心", "ADMIN,AUDITOR,OPERATOR", 11, 1, "通知发布");
        upsertMenu("/logs", "操作日志", "ADMIN,AUDITOR", 12, 1, "操作审计");
        upsertMenu("/login-logs", "登录日志", "ADMIN,AUDITOR", 13, 1, "登录审计");
        upsertMenu("/dictionaries", "数据字典", "ADMIN,AUDITOR,OPERATOR", 14, 1, "基础字典");
        upsertMenu("/reservation-rules", "预约规则", "ADMIN,AUDITOR,OPERATOR", 15, 1, "预约规则配置");
        upsertMenu("/certificate-rules", "证件规则", "ADMIN,AUDITOR,OPERATOR", 16, 1, "办证规则配置");
        upsertMenu("/reports", "统计报表", "ADMIN,AUDITOR,OPERATOR", 17, 1, "分析报表");

        if (bannerRepository.count() == 0) {
            createBanner("春季健康讲堂", "https://images.unsplash.com/photo-1519389950473-47ba0277781c", "/notifications", "INTERNAL", 1, 1, "用于首页活动推荐");
            createBanner("预约服务升级通知", "https://images.unsplash.com/photo-1497366811353-6870744d04b2", "/reservations", "INTERNAL", 2, 1, "引导查看预约新规");
            createBanner("年度证件年审提醒", "https://images.unsplash.com/photo-1450101499163-c8848c66ca85", "/certificates", "INTERNAL", 3, 1, "提醒及时办理年审");
        }

        if (permissionRepository.count() == 0) {
            createPermission("RESERVATION_EXPORT", "预约导出", "API", "导出预约数据");
            createPermission("CERTIFICATE_EXPORT", "证件导出", "API", "导出证件数据");
            createPermission("LOGIN_LOG_EXPORT", "登录日志导出", "API", "导出登录日志");
            createPermission("OPERATION_LOG_VIEW", "操作日志查看", "API", "查看操作日志");
            createPermission("NOTIFICATION_CREATE", "通知发布", "API", "发布通知公告");
            createPermission("NOTIFICATION_DELETE", "通知删除", "API", "删除通知公告");
            createPermission("USER_CREATE", "用户新增", "API", "新增后台用户");
            createPermission("USER_UPDATE", "用户编辑", "API", "编辑后台用户");
            createPermission("USER_DELETE", "用户删除", "API", "删除后台用户");
            createPermission("ELDER_USER_MOBILE_VIEW", "完整手机号查看", "API", "查看老干部完整手机号");
            createPermission("ELDER_USER_IDCARD_VIEW", "身份证信息查看", "API", "查看老干部身份证号与证件图片");
        }

        if (permissionRepository.findByCode("ELDER_USER_MOBILE_VIEW").isEmpty()) {
            createPermission("ELDER_USER_MOBILE_VIEW", "完整手机号查看", "API", "查看老干部完整手机号");
        }

        if (permissionRepository.findByCode("ELDER_USER_IDCARD_VIEW").isEmpty()) {
            createPermission("ELDER_USER_IDCARD_VIEW", "身份证信息查看", "API", "查看老干部身份证号与证件图片");
        }

        if (rolePermissionRepository.count() == 0 && permissionRepository.count() > 0) {
            grantRolePermissions("ADMIN", List.of(
                    "RESERVATION_EXPORT", "CERTIFICATE_EXPORT", "LOGIN_LOG_EXPORT", "OPERATION_LOG_VIEW",
                    "NOTIFICATION_CREATE", "NOTIFICATION_DELETE", "USER_CREATE", "USER_UPDATE", "USER_DELETE",
                    "ELDER_USER_MOBILE_VIEW", "ELDER_USER_IDCARD_VIEW"
            ));
            grantRolePermissions("AUDITOR", List.of(
                    "RESERVATION_EXPORT", "CERTIFICATE_EXPORT", "LOGIN_LOG_EXPORT", "OPERATION_LOG_VIEW"
            ));
            grantRolePermissions("OPERATOR", List.of(
                    "RESERVATION_EXPORT", "CERTIFICATE_EXPORT", "NOTIFICATION_CREATE"
            ));
        }

        if (!rolePermissionRepository.existsByRoleCodeAndPermissionCode("ADMIN", "ELDER_USER_MOBILE_VIEW")) {
            grantRolePermissions("ADMIN", List.of("ELDER_USER_MOBILE_VIEW"));
        }

        if (!rolePermissionRepository.existsByRoleCodeAndPermissionCode("ADMIN", "ELDER_USER_IDCARD_VIEW")) {
            grantRolePermissions("ADMIN", List.of("ELDER_USER_IDCARD_VIEW"));
        }

        if (reservationRuleRepository.count() == 0) {
            ReservationRule rule = new ReservationRule();
            rule.setName("标准场地预约规则");
            rule.setAdvanceDays(2);
            rule.setMaxDurationHours(4);
            rule.setAllowCancelHoursBefore(12);
            rule.setRequireApproval(1);
            rule.setDescription("适用于普通活动场地，需提前2天预约且需审核。");
            reservationRuleRepository.save(rule);
        }

        if (certificateRuleRepository.count() == 0) {
            CertificateRule rule = new CertificateRule();
            rule.setName("活动证标准办理规则");
            rule.setCertificateTypeName("老干部活动证");
            rule.setProcessingDays(3);
            rule.setNeedPhoto(1);
            rule.setMaterialRequirement("身份证正反面、近期照片、社区或单位证明");
            rule.setDescription("标准办证规则，支持首次申办与换发。");
            certificateRuleRepository.save(rule);
        }
    }

    private void createReservation(Long userId, Long venueId, String activityName, LocalDateTime start, LocalDateTime end, String status, int participants) {
        Reservation reservation = new Reservation();
        reservation.setUserId(userId);
        reservation.setVenueId(venueId);
        reservation.setActivityName(activityName);
        reservation.setStartTime(start);
        reservation.setEndTime(end);
        reservation.setStatus(status);
        reservation.setParticipants(participants);
        reservation.setPurpose("二期演示数据");
        if ("REJECTED".equals(status)) {
            reservation.setRejectReason("同类活动时间冲突");
        }
        reservationRepository.save(reservation);
    }

    private void seedActivityTimetableTemplates() {
        ActivityTimetableTemplate standard = activityTimetableTemplateRepository.findByTemplateCode("STD_DAY_6").orElse(null);
        if (standard == null) {
            standard = new ActivityTimetableTemplate();
            standard.setTemplateCode("STD_DAY_6");
            standard.setTemplateName("老干部中心标准课表");
            standard.setStatus("ENABLED");
            standard.setDescription("每日通用，上午三节、下午三节");
            standard = activityTimetableTemplateRepository.save(standard);
        }
        if (activityTimetableSlotRepository.findByTemplateIdOrderBySortOrderAscIdAsc(standard.getId()).isEmpty()) {
            createTimetableSlot(standard.getId(), "上午", "第一节", "08:30", "09:30", 1);
            createTimetableSlot(standard.getId(), "上午", "第二节", "09:30", "10:30", 2);
            createTimetableSlot(standard.getId(), "上午", "第三节", "10:30", "11:30", 3);
            createTimetableSlot(standard.getId(), "下午", "第四节", "14:30", "15:30", 4);
            createTimetableSlot(standard.getId(), "下午", "第五节", "15:30", "16:30", 5);
            createTimetableSlot(standard.getId(), "下午", "第六节", "16:30", "17:30", 6);
        }
    }

    private void createTimetableSlot(Long templateId,
                                     String periodName,
                                     String slotName,
                                     String startClock,
                                     String endClock,
                                     int sortOrder) {
        ActivityTimetableSlot slot = new ActivityTimetableSlot();
        slot.setTemplateId(templateId);
        slot.setPeriodName(periodName);
        slot.setSlotName(slotName);
        slot.setStartClock(LocalTime.parse(startClock));
        slot.setEndClock(LocalTime.parse(endClock));
        slot.setSortOrder(sortOrder);
        slot.setStatus("ENABLED");
        activityTimetableSlotRepository.save(slot);
    }

    private void createDemoElderUserIfAbsent(String username, String realName, String phone) {
        if (adminUserRepository.findByUsername(username).isPresent()) {
            return;
        }
        AdminUser user = new AdminUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode("Admin@123456"));
        user.setRealName(realName);
        user.setRoleCode("OPERATOR");
        user.setPhone(phone);
        adminUserRepository.save(user);
    }

    private void seedRealReservationSessions() {
        if (reservationRepository.findAll().stream().anyMatch(item -> "银龄智能手机课".equals(item.getActivityName()))) {
            seedFullCapacityValidationSession();
            return;
        }

        AdminUser elder01 = adminUserRepository.findByUsername("elder01").orElse(null);
        AdminUser elder02 = adminUserRepository.findByUsername("elder02").orElse(null);
        AdminUser elder03 = adminUserRepository.findByUsername("elder03").orElse(null);
        AdminUser elder04 = adminUserRepository.findByUsername("elder04").orElse(null);
        AdminUser elder05 = adminUserRepository.findByUsername("elder05").orElse(null);
        Venue healthClassroom = venueRepository.findAll().stream().filter(item -> "银龄健康教室".equals(item.getName())).findFirst().orElse(null);
        Venue danceHall = venueRepository.findAll().stream().filter(item -> "多功能舞蹈厅".equals(item.getName())).findFirst().orElse(null);
        Venue paintingRoom = venueRepository.findAll().stream().filter(item -> "书画活动室".equals(item.getName())).findFirst().orElse(null);

        if (elder01 == null || elder02 == null || elder03 == null || elder04 == null || elder05 == null || healthClassroom == null || danceHall == null || paintingRoom == null) {
            return;
        }

        LocalDateTime smartPhoneStart = LocalDateTime.now().plusDays(2).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime smartPhoneEnd = smartPhoneStart.plusHours(2);
        createReservation(elder01.getId(), healthClassroom.getId(), "银龄智能手机课", smartPhoneStart, smartPhoneEnd, "APPROVED", 8);
        createReservation(elder02.getId(), healthClassroom.getId(), "银龄智能手机课", smartPhoneStart, smartPhoneEnd, "APPROVED", 10);
        createReservation(elder03.getId(), healthClassroom.getId(), "银龄智能手机课", smartPhoneStart, smartPhoneEnd, "PENDING", 7);
        createReservation(elder04.getId(), healthClassroom.getId(), "银龄智能手机课", smartPhoneStart, smartPhoneEnd, "PENDING", 5);

        LocalDateTime danceStart = LocalDateTime.now().plusDays(3).withHour(14).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime danceEnd = danceStart.plusHours(2);
        createReservation(elder02.getId(), danceHall.getId(), "交谊舞体验课", danceStart, danceEnd, "APPROVED", 20);
        createReservation(elder03.getId(), danceHall.getId(), "交谊舞体验课", danceStart, danceEnd, "PENDING", 12);
        createReservation(elder05.getId(), danceHall.getId(), "交谊舞体验课", danceStart, danceEnd, "REJECTED", 6);

        LocalDateTime paintingStart = LocalDateTime.now().plusDays(4).withHour(9).withMinute(30).withSecond(0).withNano(0);
        LocalDateTime paintingEnd = paintingStart.plusHours(2);
        createReservation(elder04.getId(), paintingRoom.getId(), "国画入门班", paintingStart, paintingEnd, "APPROVED", 12);
        createReservation(elder05.getId(), paintingRoom.getId(), "国画入门班", paintingStart, paintingEnd, "PENDING", 6);

        seedFullCapacityValidationSession();
    }

    private void seedFullCapacityValidationSession() {
        if (reservationRepository.findAll().stream().anyMatch(item -> "慢病管理课堂-满员校验".equals(item.getActivityName()))) {
            return;
        }
        AdminUser elder01 = adminUserRepository.findByUsername("elder01").orElse(null);
        AdminUser elder02 = adminUserRepository.findByUsername("elder02").orElse(null);
        AdminUser elder03 = adminUserRepository.findByUsername("elder03").orElse(null);
        AdminUser elder04 = adminUserRepository.findByUsername("elder04").orElse(null);
        Venue healthClassroom = venueRepository.findAll().stream().filter(item -> "银龄健康教室".equals(item.getName())).findFirst().orElse(null);
        if (elder01 == null || elder02 == null || elder03 == null || elder04 == null || healthClassroom == null) {
            return;
        }

        LocalDateTime start = LocalDateTime.now().plusDays(6).withHour(14).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime end = start.plusHours(2);
        createReservation(elder01.getId(), healthClassroom.getId(), "慢病管理课堂-满员校验", start, end, "APPROVED", 18);
        createReservation(elder02.getId(), healthClassroom.getId(), "慢病管理课堂-满员校验", start, end, "PENDING", 8);
        createReservation(elder03.getId(), healthClassroom.getId(), "慢病管理课堂-满员校验", start, end, "PENDING", 7);
        createReservation(elder04.getId(), healthClassroom.getId(), "慢病管理课堂-满员校验", start, end, "PENDING", 5);
    }

    private void seedBulkPendingReservationsForValidation() {
        String activityName = "绘画活动-批量校验";
        if (reservationRepository.findAll().stream().anyMatch(item -> activityName.equals(item.getActivityName()))) {
            return;
        }

        Venue venue = venueRepository.findAll().stream().filter(item -> "A座303活动室".equals(item.getName())).findFirst().orElse(null);
        if (venue == null) {
            return;
        }

        LocalDateTime start = LocalDateTime.now().plusDays(7).withHour(9).withMinute(30).withSecond(0).withNano(0);
        LocalDateTime end = start.plusHours(2);

        for (int i = 1; i <= 50; i++) {
            String username = String.format("elder_batch_%02d", i);
            String realName = String.format("绘画学员%02d", i);
            String phone = String.format("139%08d", i);
            AdminUser user = getOrCreateDemoUser(username, realName, phone);
            createReservation(user.getId(), venue.getId(), activityName, start, end, "PENDING", 1);
        }
    }

    private AdminUser getOrCreateDemoUser(String username, String realName, String phone) {
        return adminUserRepository.findByUsername(username).orElseGet(() -> {
            AdminUser user = new AdminUser();
            user.setUsername(username);
            user.setPassword(passwordEncoder.encode("Admin@123456"));
            user.setRealName(realName);
            user.setRoleCode("OPERATOR");
            user.setPhone(phone);
            return adminUserRepository.save(user);
        });
    }

    private void createCertificate(Long userId, Long typeId, String applyContent, String materials, String status, String rejectReason) {
        CertificateApplication app = new CertificateApplication();
        app.setUserId(userId);
        app.setCertificateTypeId(typeId);
        app.setApplyContent(applyContent);
        app.setMaterials(materials);
        app.setStatus(status);
        app.setRejectReason(rejectReason);
        app.setReviewTime("PENDING".equals(status) ? null : LocalDateTime.now().minusDays(1));
        certificateApplicationRepository.save(app);
    }

    private void createNotification(String title, String content, String type) {
        Notification notification = new Notification();
        notification.setTitle(title);
        notification.setContent(content);
        notification.setType(type);
        notification.setTargetType("ALL");
        notification.setPublishTime(LocalDateTime.now().minusHours(2));
        notificationRepository.save(notification);
    }

    private void createDictionary(String typeCode, String itemCode, String itemName, String itemValue, int sortNo, String remark) {
        DataDictionary item = new DataDictionary();
        item.setTypeCode(typeCode);
        item.setItemCode(itemCode);
        item.setItemName(itemName);
        item.setItemValue(itemValue);
        item.setSortNo(sortNo);
        item.setRemark(remark);
        dataDictionaryRepository.save(item);
    }

    private void seedVenueTypeDictionaries() {
        ensureDictionary("VENUE_TYPE", "DANCE", "舞蹈", "dance", 1, "舞蹈、形体课程和团体排练场地");
        ensureDictionary("VENUE_TYPE", "MULTI_ROOM", "多功能", "multi_room", 2, "综合活动、排练和临时教学空间");
        ensureDictionary("VENUE_TYPE", "LECTURE", "讲座培训", "lecture", 3, "讲座、培训、课堂类场地");
        ensureDictionary("VENUE_TYPE", "OFFICE_SERVICE", "办公服务", "office_service", 4, "接待、办公、服务窗口相关空间");
        ensureDictionary("VENUE_TYPE", "CULTURE_SPORT", "文体活动", "culture_sport", 5, "文体活动和日常兴趣小组空间");
        ensureDictionary("VENUE_TYPE", "MEETING_STUDY", "会议学习", "meeting_study", 6, "会议、学习、研讨类场地");
        ensureDictionary("VENUE_TYPE", "CATERING_LOGISTICS", "餐饮后勤", "catering_logistics", 7, "餐饮、后勤和辅助服务空间");
        ensureDictionary("VENUE_TYPE", "PAINTING_STUDY", "书画学习", "painting_study", 8, "书画、手工和静态学习空间");
        ensureDictionary("VENUE_TYPE", "EXHIBITION_EXPERIENCE", "展示体验", "exhibition_experience", 9, "展示、体验和互动参观空间");
        ensureDictionary("VENUE_TYPE", "HEALTH_SERVICE", "保健服务", "health_service", 10, "保健、康复和健康服务空间");
        ensureDictionary("VENUE_TYPE", "PUBLIC_SPACE", "公共空间", "public_space", 11, "公共通行、等候和共享空间");
        ensureDictionary("VENUE_TYPE", "RESERVED_SPACE", "预留空间", "reserved_space", 12, "暂未明确用途或预留扩展空间");
        ensureDictionary("VENUE_TYPE", "STORAGE_LOGISTICS", "库房后勤", "storage_logistics", 13, "库房、仓储和后勤保障空间");
    }

    private void ensureDictionary(String typeCode, String itemCode, String itemName, String itemValue, int sortNo, String remark) {
        boolean exists = dataDictionaryRepository.findAll().stream()
                .anyMatch(item -> typeCode.equals(item.getTypeCode()) && itemCode.equals(item.getItemCode()));
        if (!exists) {
            createDictionary(typeCode, itemCode, itemName, itemValue, sortNo, remark);
        }
    }

    private void syncAdminUsersToUnifiedAccount() {
        for (AdminUser adminUser : adminUserRepository.findAll()) {
            UserAccount account = userAccountRepository.findByMobile(adminUser.getPhone()).orElseGet(() -> {
                UserAccount created = new UserAccount();
                created.setUserType("ADMIN");
                created.setRoleCode(adminUser.getRoleCode());
                created.setDisplayName(adminUser.getRealName());
                created.setRealName(adminUser.getRealName());
                created.setMobile(adminUser.getPhone());
                created.setVerifyStatus("APPROVED");
                created.setAccountStatus(adminUser.getStatus() == 1 ? "ENABLED" : "DISABLED");
                return userAccountRepository.save(created);
            });
            account.setUserType("ADMIN");
            account.setRoleCode(adminUser.getRoleCode());
            account.setDisplayName(adminUser.getRealName());
            account.setRealName(adminUser.getRealName());
            account.setMobile(adminUser.getPhone());
            account.setVerifyStatus("APPROVED");
            account.setAccountStatus(adminUser.getStatus() == 1 ? "ENABLED" : "DISABLED");
            userAccountRepository.save(account);

            if (userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("PASSWORD", adminUser.getUsername(), "ACTIVE").isEmpty()) {
                UserAuthBinding binding = new UserAuthBinding();
                binding.setUserId(account.getId());
                binding.setAuthType("PASSWORD");
                binding.setAuthSubject(adminUser.getUsername());
                binding.setCredentialHash(adminUser.getPassword());
                binding.setIsPrimary(1);
                binding.setBindingStatus("ACTIVE");
                userAuthBindingRepository.save(binding);
            }
            if (adminUser.getPhone() != null && !adminUser.getPhone().isBlank()
                    && userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("SMS", adminUser.getPhone(), "ACTIVE").isEmpty()) {
                UserAuthBinding smsBinding = new UserAuthBinding();
                smsBinding.setUserId(account.getId());
                smsBinding.setAuthType("SMS");
                smsBinding.setAuthSubject(adminUser.getPhone());
                smsBinding.setIsPrimary(0);
                smsBinding.setBindingStatus("ACTIVE");
                userAuthBindingRepository.save(smsBinding);
            }
        }
    }

    private void createPolicy(String scopeType,
                              String scopeValue,
                              int allowPassword,
                              int allowWechat,
                              int allowSms,
                              int requireMfa,
                              int maxFailCount,
                              int lockMinutes,
                              int captchaAfterFail,
                              int passwordExpireDays,
                              int smsSendLimitPerHour) {
        AuthPolicy policy = new AuthPolicy();
        policy.setScopeType(scopeType);
        policy.setScopeValue(scopeValue);
        policy.setAllowPasswordLogin(allowPassword);
        policy.setAllowWechatLogin(allowWechat);
        policy.setAllowSmsLogin(allowSms);
        policy.setRequireMfa(requireMfa);
        policy.setMaxFailCount(maxFailCount);
        policy.setLockMinutes(lockMinutes);
        policy.setCaptchaAfterFailCount(captchaAfterFail);
        policy.setPasswordExpireDays(passwordExpireDays);
        policy.setSmsSendLimitPerHour(smsSendLimitPerHour);
        authPolicyRepository.save(policy);
    }

    private void ensureAdminAuthPolicy() {
        AuthPolicy policy = authPolicyRepository.findByScopeTypeAndScopeValue("USER_TYPE", "ADMIN").orElse(null);
        if (policy == null) {
            createPolicy("USER_TYPE", "ADMIN", 1, 0, 0, 1, 5, 15, 3, 90, 2);
            return;
        }
        policy.setAllowPasswordLogin(1);
        policy.setAllowWechatLogin(0);
        policy.setAllowSmsLogin(0);
        policy.setRequireMfa(1);
        policy.setMaxFailCount(5);
        policy.setLockMinutes(15);
        policy.setCaptchaAfterFailCount(3);
        policy.setPasswordExpireDays(90);
        policy.setSmsSendLimitPerHour(2);
        authPolicyRepository.save(policy);
    }

    private void createDepartment(String code, String name, String leader, String contactPhone, String description) {
        Department entity = new Department();
        entity.setCode(code);
        entity.setName(name);
        entity.setLeader(leader);
        entity.setContactPhone(contactPhone);
        entity.setDescription(description);
        departmentRepository.save(entity);
    }

    private void createPosition(String code, String name, Long departmentId, String levelName, String description) {
        Position entity = new Position();
        entity.setCode(code);
        entity.setName(name);
        entity.setDepartmentId(departmentId);
        entity.setLevelName(levelName);
        entity.setDescription(description);
        positionRepository.save(entity);
    }

    private void createMenu(String path, String name, String requiredRoles, int sortNo, int visible, String remark) {
        MenuConfig entity = new MenuConfig();
        entity.setPath(path);
        entity.setName(name);
        entity.setRequiredRoles(requiredRoles);
        entity.setSortNo(sortNo);
        entity.setVisible(visible);
        entity.setRemark(remark);
        menuConfigRepository.save(entity);
    }

    private void upsertMenu(String path, String name, String requiredRoles, int sortNo, int visible, String remark) {
        MenuConfig entity = menuConfigRepository.findByPath(path).orElseGet(MenuConfig::new);
        entity.setPath(path);
        entity.setName(name);
        entity.setRequiredRoles(requiredRoles);
        entity.setSortNo(sortNo);
        entity.setVisible(visible);
        entity.setRemark(remark);
        menuConfigRepository.save(entity);
    }

    private void createBanner(String title, String imageUrl, String linkUrl, String targetType, int sortNo, int status, String description) {
        Banner entity = new Banner();
        entity.setTitle(title);
        entity.setImageUrl(imageUrl);
        entity.setLinkUrl(linkUrl);
        entity.setTargetType(targetType);
        entity.setSortNo(sortNo);
        entity.setStatus(status);
        entity.setDescription(description);
        bannerRepository.save(entity);
    }

    private void createPermission(String code, String name, String type, String description) {
        Permission permission = new Permission();
        permission.setCode(code);
        permission.setName(name);
        permission.setType(type);
        permission.setDescription(description);
        permissionRepository.save(permission);
    }

    private void grantRolePermissions(String roleCode, List<String> codes) {
        for (String code : codes) {
            RolePermission rolePermission = new RolePermission();
            rolePermission.setRoleCode(roleCode);
            rolePermission.setPermissionCode(code);
            rolePermissionRepository.save(rolePermission);
        }
    }
}
