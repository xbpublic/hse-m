package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.Department;
import com.olderadmin.model.Position;
import com.olderadmin.repository.DepartmentRepository;
import com.olderadmin.repository.PositionRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/positions")
@RequiredArgsConstructor
public class PositionController {

    private final PositionRepository positionRepository;
    private final DepartmentRepository departmentRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<Position>> list(@RequestParam(defaultValue = "") String keyword,
                                                    @RequestParam(required = false) Long departmentId,
                                                    @RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size) {
        Map<Long, String> departmentNameMap = buildDepartmentMap();
        List<Position> filtered = positionRepository.findAll().stream()
                .filter(item -> departmentId == null || departmentId.equals(item.getDepartmentId()))
                .filter(item -> keyword.isBlank()
                        || contains(item.getName(), keyword)
                        || contains(item.getCode(), keyword)
                        || contains(departmentNameMap.get(item.getDepartmentId()), keyword))
                .sorted(Comparator.comparing(Position::getId).reversed())
                .map(item -> {
                    item.setDepartmentName(departmentNameMap.getOrDefault(item.getDepartmentId(), "未分配部门"));
                    return item;
                })
                .toList();
        return ApiResponse.ok(paginate(filtered, page, size));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Position> create(@RequestBody Position request, HttpServletRequest httpServletRequest) {
        if (positionRepository.findByCode(request.getCode()).isPresent()) {
            throw new BizException("岗位编码已存在");
        }
        validateDepartment(request.getDepartmentId());
        request.setId(null);
        Position saved = positionRepository.save(request);
        saved.setDepartmentName(departmentRepository.findById(saved.getDepartmentId()).map(Department::getName).orElse("未分配部门"));
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "岗位管理", "新增岗位", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null, "code=" + saved.getCode()));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Position> update(@PathVariable Long id, @RequestBody Position request, HttpServletRequest httpServletRequest) {
        Position entity = positionRepository.findById(id).orElseThrow(() -> new BizException("岗位不存在"));
        positionRepository.findByCode(request.getCode())
                .filter(item -> !item.getId().equals(id))
                .ifPresent(item -> {
                    throw new BizException("岗位编码已存在");
                });
        validateDepartment(request.getDepartmentId());
        entity.setCode(request.getCode());
        entity.setName(request.getName());
        entity.setDepartmentId(request.getDepartmentId());
        entity.setLevelName(request.getLevelName());
        entity.setDescription(request.getDescription());
        entity.setStatus(request.getStatus());
        Position saved = positionRepository.save(entity);
        saved.setDepartmentName(departmentRepository.findById(saved.getDepartmentId()).map(Department::getName).orElse("未分配部门"));
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "岗位管理", "更新岗位", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null, "id=" + saved.getId()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        Position entity = positionRepository.findById(id).orElseThrow(() -> new BizException("岗位不存在"));
        positionRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "岗位管理", "删除岗位", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(entity.getName(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }

    private Map<Long, String> buildDepartmentMap() {
        Map<Long, String> map = new HashMap<>();
        for (Department department : departmentRepository.findAll()) {
            map.put(department.getId(), department.getName());
        }
        return map;
    }

    private void validateDepartment(Long departmentId) {
        if (departmentId == null || departmentRepository.findById(departmentId).isEmpty()) {
            throw new BizException("请选择有效部门");
        }
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private PageResponse<Position> paginate(List<Position> source, int page, int size) {
        int fromIndex = Math.max((page - 1) * size, 0);
        int toIndex = Math.min(fromIndex + size, source.size());
        List<Position> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<Position>builder().records(records).total(source.size()).page(page).size(size).build();
    }
}
