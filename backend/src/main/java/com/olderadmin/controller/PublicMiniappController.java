package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.dto.activity.UserActivityOccurrenceQuery;
import com.olderadmin.service.ActivityScheduleService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/public/miniapp")
@RequiredArgsConstructor
public class PublicMiniappController {

    private final ActivityScheduleService activityScheduleService;

    @GetMapping("/center-info")
    public ApiResponse<CenterInfoResponse> centerInfo() {
        CenterInfoResponse response = new CenterInfoResponse();
        response.setName("榆林老干部活动中心");
        response.setSummary("为老干部提供活动、课程、文化体验和健康服务。");
        response.setOpeningHours("上午 8:00-12:00，下午 14:00-17:30");
        response.setResources(List.of("舞蹈活动室", "棋牌室", "多功能活动室", "科技文化体验室", "保健室", "书画创作室"));
        response.setAddress("榆林老干部活动中心");
        response.setPhone("请以活动中心现场公告为准");
        return ApiResponse.ok(response);
    }

    @GetMapping("/activity-occurrences")
    public ApiResponse<PageResponse<ActivityScheduleService.UserOccurrenceItem>> activityOccurrences(
            @ModelAttribute UserActivityOccurrenceQuery request) {
        ActivityScheduleService.UserOccurrenceQuery query = new ActivityScheduleService.UserOccurrenceQuery();
        query.setVenueId(request.getVenueId());
        query.setTemplateId(request.getTemplateId());
        query.setCategory(request.getCategory());
        query.setKeyword(request.getKeyword());
        query.setStartDate(request.getStartDate());
        query.setEndDate(request.getEndDate());
        query.setOnlyBookable(request.isOnlyBookable());
        query.setPage(request.currentPage());
        query.setSize(request.currentPageSize());
        return ApiResponse.ok(activityScheduleService.listPublicOccurrences(query));
    }

    @Data
    public static class CenterInfoResponse {
        private String name;
        private String summary;
        private String openingHours;
        private List<String> resources;
        private String address;
        private String phone;
    }
}
