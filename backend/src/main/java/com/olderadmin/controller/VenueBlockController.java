package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.dto.facility.VenueBlockCancelRequest;
import com.olderadmin.dto.facility.VenueBlockQuery;
import com.olderadmin.dto.facility.VenueBlockRequest;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import com.olderadmin.service.VenueBlockService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/admin/venue-blocks")
@RequiredArgsConstructor
public class VenueBlockController {

    private final VenueBlockService venueBlockService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<VenueBlockService.VenueBlockResponse>> list(@Valid @ModelAttribute VenueBlockQuery query) {
        return ApiResponse.ok(venueBlockService.list(query));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<VenueBlockService.VenueBlockResponse> create(@Valid @RequestBody VenueBlockRequest request,
                                                                    HttpServletRequest httpServletRequest) {
        VenueBlockService.VenueBlockResponse saved = venueBlockService.create(request);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "场地管理", "新增场地封场", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getBlockName(), "adminVenueBlock", null,
                        "venueId=" + saved.getVenueId() + ";blockType=" + saved.getBlockType() + ";startTime=" + saved.getStartTime()));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<VenueBlockService.VenueBlockResponse> update(@PathVariable Long id,
                                                                    @Valid @RequestBody VenueBlockRequest request,
                                                                    HttpServletRequest httpServletRequest) {
        VenueBlockService.VenueBlockResponse saved = venueBlockService.update(id, request);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "场地管理", "编辑场地封场", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getBlockName(), "adminVenueBlock", null,
                        "blockId=" + saved.getId() + ";venueId=" + saved.getVenueId() + ";blockType=" + saved.getBlockType()));
        return ApiResponse.ok(saved);
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<VenueBlockService.VenueBlockResponse> cancel(@PathVariable Long id,
                                                                    @Valid @RequestBody VenueBlockCancelRequest request,
                                                                    HttpServletRequest httpServletRequest) {
        VenueBlockService.VenueBlockResponse saved = venueBlockService.cancel(id, request);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "场地管理", "失效场地封场", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getBlockName(), "adminVenueBlock", null,
                        "blockId=" + saved.getId() + ";venueId=" + saved.getVenueId() + ";status=" + saved.getStatus()));
        return ApiResponse.ok(saved);
    }
}
