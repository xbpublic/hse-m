package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ReservationRule;
import com.olderadmin.repository.ReservationRuleRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/reservation-rules")
@RequiredArgsConstructor
public class ReservationRuleController {

    private final ReservationRuleRepository reservationRuleRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<List<ReservationRule>> list() {
        return ApiResponse.ok(reservationRuleRepository.findAll(Sort.by(Sort.Direction.DESC, "id")));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ReservationRule> create(@RequestBody ReservationRule request, HttpServletRequest httpServletRequest) {
        request.setId(null);
        ReservationRule saved = reservationRuleRepository.save(request);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "预约规则", "新增预约规则", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null, "status=" + saved.getStatus()));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ReservationRule> update(@PathVariable Long id, @RequestBody ReservationRule request, HttpServletRequest httpServletRequest) {
        ReservationRule entity = reservationRuleRepository.findById(id).orElseThrow(() -> new BizException("预约规则不存在"));
        entity.setName(request.getName());
        entity.setAdvanceDays(request.getAdvanceDays());
        entity.setMaxDurationHours(request.getMaxDurationHours());
        entity.setAllowCancelHoursBefore(request.getAllowCancelHoursBefore());
        entity.setRequireApproval(request.getRequireApproval());
        entity.setStatus(request.getStatus());
        entity.setDescription(request.getDescription());
        ReservationRule saved = reservationRuleRepository.save(entity);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "预约规则", "更新预约规则", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null, "id=" + saved.getId()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        ReservationRule entity = reservationRuleRepository.findById(id).orElseThrow(() -> new BizException("预约规则不存在"));
        reservationRuleRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "预约规则", "删除预约规则", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(entity.getName(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }
}
