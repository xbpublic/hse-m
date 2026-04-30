package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.MenuConfig;
import com.olderadmin.repository.MenuConfigRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/menu-configs")
@RequiredArgsConstructor
public class MenuConfigController {

    private final MenuConfigRepository menuConfigRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<MenuConfig>> list(@RequestParam(defaultValue = "") String keyword,
                                                      @RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        List<MenuConfig> filtered = menuConfigRepository.findAll().stream()
                .filter(item -> keyword.isBlank()
                        || contains(item.getName(), keyword)
                        || contains(item.getPath(), keyword)
                        || contains(item.getRequiredRoles(), keyword))
                .sorted(Comparator.comparing(MenuConfig::getSortNo).thenComparing(MenuConfig::getId))
                .toList();
        return ApiResponse.ok(paginate(filtered, page, size));
    }

    @GetMapping("/enabled")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<List<MenuConfig>> enabled() {
        return ApiResponse.ok(menuConfigRepository.findByVisibleOrderBySortNoAscIdAsc(1));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<MenuConfig> create(@RequestBody MenuConfig request, HttpServletRequest httpServletRequest) {
        if (menuConfigRepository.findByPath(request.getPath()).isPresent()) {
            throw new BizException("菜单路径已存在");
        }
        request.setId(null);
        MenuConfig saved = menuConfigRepository.save(request);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "菜单管理", "新增菜单", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null, "path=" + saved.getPath()));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<MenuConfig> update(@PathVariable Long id, @RequestBody MenuConfig request, HttpServletRequest httpServletRequest) {
        MenuConfig entity = menuConfigRepository.findById(id).orElseThrow(() -> new BizException("菜单配置不存在"));
        menuConfigRepository.findByPath(request.getPath())
                .filter(item -> !item.getId().equals(id))
                .ifPresent(item -> {
                    throw new BizException("菜单路径已存在");
                });
        entity.setPath(request.getPath());
        entity.setName(request.getName());
        entity.setRequiredRoles(request.getRequiredRoles());
        entity.setSortNo(request.getSortNo());
        entity.setVisible(request.getVisible());
        entity.setRemark(request.getRemark());
        MenuConfig saved = menuConfigRepository.save(entity);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "菜单管理", "更新菜单", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getName(), "list", null, "id=" + saved.getId()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        MenuConfig entity = menuConfigRepository.findById(id).orElseThrow(() -> new BizException("菜单配置不存在"));
        menuConfigRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "菜单管理", "删除菜单", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(entity.getName(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private PageResponse<MenuConfig> paginate(List<MenuConfig> source, int page, int size) {
        int fromIndex = Math.max((page - 1) * size, 0);
        int toIndex = Math.min(fromIndex + size, source.size());
        List<MenuConfig> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<MenuConfig>builder().records(records).total(source.size()).page(page).size(size).build();
    }
}
