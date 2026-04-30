package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.config.FileAccessProperties;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.Banner;
import com.olderadmin.repository.BannerRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/banners")
@RequiredArgsConstructor
public class BannerController {

    private final BannerRepository bannerRepository;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;
    private final FileAccessProperties fileAccessProperties;

    private static final Pattern WINDOWS_PATH = Pattern.compile("^[A-Za-z]:\\\\.*");

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<Banner>> list(@RequestParam(defaultValue = "") String keyword,
                                                  @RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "10") int size) {
        List<Banner> filtered = bannerRepository.findAll().stream()
                .filter(item -> keyword.isBlank()
                        || contains(item.getTitle(), keyword)
                        || contains(item.getTargetType(), keyword))
                .sorted(Comparator.comparing(Banner::getSortNo).thenComparing(Banner::getId).reversed())
                .toList();
        return ApiResponse.ok(paginate(filtered, page, size));
    }

    @GetMapping("/enabled")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<List<Banner>> enabled() {
        return ApiResponse.ok(bannerRepository.findAll().stream()
                .filter(item -> item.getStatus() == 1)
                .sorted(Comparator.comparing(Banner::getSortNo).thenComparing(Banner::getId))
                .toList());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Banner> create(@RequestBody Banner request, HttpServletRequest httpServletRequest) {
        request.setId(null);
        normalizeAndValidate(request);
        Banner saved = bannerRepository.save(request);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "Banner管理", "新增Banner", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getTitle(), "list", null, "targetType=" + saved.getTargetType()));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Banner> update(@PathVariable Long id, @RequestBody Banner request, HttpServletRequest httpServletRequest) {
        Banner entity = bannerRepository.findById(id).orElseThrow(() -> new BizException("Banner 不存在"));
        normalizeAndValidate(request);
        entity.setTitle(request.getTitle());
        entity.setImageUrl(request.getImageUrl());
        entity.setLinkUrl(request.getLinkUrl());
        entity.setTargetType(request.getTargetType());
        entity.setSortNo(request.getSortNo());
        entity.setStatus(request.getStatus());
        entity.setDescription(request.getDescription());
        Banner saved = bannerRepository.save(entity);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "Banner管理", "更新Banner", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getTitle(), "list", null, "id=" + saved.getId()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        Banner entity = bannerRepository.findById(id).orElseThrow(() -> new BizException("Banner 不存在"));
        bannerRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "Banner管理", "删除Banner", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(entity.getTitle(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private PageResponse<Banner> paginate(List<Banner> source, int page, int size) {
        int fromIndex = Math.max((page - 1) * size, 0);
        int toIndex = Math.min(fromIndex + size, source.size());
        List<Banner> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<Banner>builder().records(records).total(source.size()).page(page).size(size).build();
    }

    private void normalizeAndValidate(Banner request) {
        if (request.getTitle() == null || request.getTitle().isBlank()) {
            throw new BizException("Banner 标题不能为空");
        }
        request.setTitle(request.getTitle().trim());
        request.setTargetType(request.getTargetType() == null || request.getTargetType().isBlank() ? "INTERNAL" : request.getTargetType().trim().toUpperCase(Locale.ROOT));
        request.setImageUrl(normalizePublicAsset(request.getImageUrl(), true));
        request.setLinkUrl(normalizePublicAsset(request.getLinkUrl(), false));
    }

    private String normalizePublicAsset(String rawValue, boolean required) {
        String value = rawValue == null ? "" : rawValue.trim();
        if (value.isEmpty()) {
            if (required) {
                throw new BizException("图片地址不能为空");
            }
            return value;
        }
        if (WINDOWS_PATH.matcher(value).matches() || value.startsWith("\\\\") || value.startsWith("file:")) {
            throw new BizException("不支持本地或磁盘路径，请使用公开资源地址或站内相对路径");
        }
        String lowerValue = value.toLowerCase(Locale.ROOT);
        if (lowerValue.contains("localhost") || lowerValue.contains("127.0.0.1") || lowerValue.contains("0.0.0.0")) {
            throw new BizException("不允许使用本地测试地址，请使用可发布的公开资源地址");
        }
        if (lowerValue.startsWith("javascript:") || lowerValue.startsWith("data:")) {
            throw new BizException("不支持该资源地址协议");
        }
        if (value.contains(" ")) {
            throw new BizException("资源地址不能包含空格");
        }
        if (value.startsWith("http://") || value.startsWith("https://") || value.startsWith("/")) {
            return value;
        }
        if (!fileAccessProperties.getPublicBaseUrl().isBlank()) {
            return value;
        }
        throw new BizException("请使用以 / 开头的站内相对路径，或完整的 http/https 公开地址");
    }
}
