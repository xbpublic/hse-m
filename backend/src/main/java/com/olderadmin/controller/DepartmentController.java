package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.Department;
import com.olderadmin.repository.DepartmentRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private final DepartmentRepository departmentRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<Department>> list(@RequestParam(defaultValue = "") String keyword,
                                                      @RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "10") int size) {
        List<Department> filtered = departmentRepository.findAll().stream()
                .filter(item -> keyword.isBlank()
                        || contains(item.getName(), keyword)
                        || contains(item.getCode(), keyword)
                        || contains(item.getLeader(), keyword))
                .sorted(Comparator.comparing(Department::getId).reversed())
                .toList();
        return ApiResponse.ok(paginate(filtered, page, size));
    }

    @GetMapping("/all")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<List<Department>> all() {
        return ApiResponse.ok(departmentRepository.findAll().stream()
                .sorted(Comparator.comparing(Department::getName))
                .toList());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Department> create(@RequestBody Department request, HttpServletRequest httpServletRequest) {
        if (departmentRepository.findByCode(request.getCode()).isPresent()) {
            throw new BizException("部门编码已存在");
        }
        request.setId(null);
        Department saved = departmentRepository.save(request);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "部门管理", "新增部门", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null, "code=" + saved.getCode()));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Department> update(@PathVariable Long id, @RequestBody Department request, HttpServletRequest httpServletRequest) {
        Department entity = departmentRepository.findById(id).orElseThrow(() -> new BizException("部门不存在"));
        departmentRepository.findByCode(request.getCode())
                .filter(item -> !item.getId().equals(id))
                .ifPresent(item -> {
                    throw new BizException("部门编码已存在");
                });
        entity.setCode(request.getCode());
        entity.setName(request.getName());
        entity.setLeader(request.getLeader());
        entity.setContactPhone(request.getContactPhone());
        entity.setDescription(request.getDescription());
        entity.setStatus(request.getStatus());
        Department saved = departmentRepository.save(entity);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "部门管理", "更新部门", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null, "id=" + saved.getId()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        Department entity = departmentRepository.findById(id).orElseThrow(() -> new BizException("部门不存在"));
        departmentRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "部门管理", "删除部门", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(entity.getName(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private PageResponse<Department> paginate(List<Department> source, int page, int size) {
        int fromIndex = Math.max((page - 1) * size, 0);
        int toIndex = Math.min(fromIndex + size, source.size());
        List<Department> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<Department>builder().records(records).total(source.size()).page(page).size(size).build();
    }
}
