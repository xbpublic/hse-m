package com.olderadmin.service;

import com.olderadmin.common.PageResponse;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.dto.activity.ActivityTimetableTemplateQuery;
import com.olderadmin.dto.activity.ActivityTimetableTemplateRequest;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ActivityTimetableSlot;
import com.olderadmin.model.ActivityTimetableTemplate;
import com.olderadmin.repository.ActivityTimetableSlotRepository;
import com.olderadmin.repository.ActivityTimetableTemplateRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ActivityTimetableTemplateService {

    private final ActivityTimetableTemplateRepository templateRepository;
    private final ActivityTimetableSlotRepository slotRepository;

    public PageResponse<TimetableTemplateView> list(ActivityTimetableTemplateQuery query) {
        Pageable pageable = PageRequest.of(
                Math.max(query.currentPage(), 1) - 1,
                Math.max(query.currentPageSize(), 1),
                Sort.by(Sort.Direction.DESC, "updatedAt", "id"));
        Page<ActivityTimetableTemplate> page = templateRepository.findAll(buildSpecification(query), pageable);
        Map<Long, List<ActivityTimetableSlot>> slotMap = loadSlotMap(page.getContent());
        return PageResponse.from(page.map(item -> toView(item, slotMap.getOrDefault(item.getId(), List.of()))));
    }

    public TimetableTemplateView detail(Long id) {
        ActivityTimetableTemplate template = requireTemplate(id);
        return toView(template, slotRepository.findByTemplateIdOrderBySortOrderAscIdAsc(id));
    }

    @Transactional
    public TimetableTemplateView create(ActivityTimetableTemplateRequest request) {
        ActivityTimetableTemplate entity = new ActivityTimetableTemplate();
        applyTemplate(entity, request);
        ActivityTimetableTemplate saved = saveTemplate(entity);
        replaceSlots(saved.getId(), request.getSlots());
        return detail(saved.getId());
    }

    @Transactional
    public TimetableTemplateView update(Long id, ActivityTimetableTemplateRequest request) {
        ActivityTimetableTemplate entity = requireTemplate(id);
        applyTemplate(entity, request);
        ActivityTimetableTemplate saved = saveTemplate(entity);
        replaceSlots(saved.getId(), request.getSlots());
        return detail(saved.getId());
    }

    @Transactional
    public TimetableTemplateView delete(Long id) {
        TimetableTemplateView deleted = detail(id);
        slotRepository.deleteByTemplateId(id);
        templateRepository.deleteById(id);
        return deleted;
    }

    public ActivityTimetableSlot requireEnabledSlot(Long templateId, Long slotId) {
        if (slotId == null) {
            return null;
        }
        ActivityTimetableSlot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.RESOURCE_NOT_FOUND, "课程表时段不存在"));
        if (templateId != null && !templateId.equals(slot.getTemplateId())) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.INVALID_PARAM, "课程表模板与时段不匹配");
        }
        ActivityTimetableTemplate template = requireTemplate(slot.getTemplateId());
        if (!"ENABLED".equals(template.getStatus()) || !"ENABLED".equals(slot.getStatus())) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.BIZ_RULE_VIOLATION, "课程表模板或时段已停用");
        }
        return slot;
    }

    public ActivityTimetableTemplate requireTemplate(Long id) {
        return templateRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.RESOURCE_NOT_FOUND, "课程表模板不存在"));
    }

    private Specification<ActivityTimetableTemplate> buildSpecification(ActivityTimetableTemplateQuery query) {
        return (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            String keyword = trimToNull(query.getKeyword());
            if (keyword != null) {
                String like = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("templateName")), like),
                        cb.like(cb.lower(root.get("templateCode")), like),
                        cb.like(cb.lower(root.get("description")), like)
                ));
            }
            String status = trimToNull(query.getStatus());
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return predicates.isEmpty() ? cb.conjunction() : cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Map<Long, List<ActivityTimetableSlot>> loadSlotMap(List<ActivityTimetableTemplate> templates) {
        List<Long> ids = templates.stream().map(ActivityTimetableTemplate::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<ActivityTimetableSlot>> result = new LinkedHashMap<>();
        for (ActivityTimetableSlot slot : slotRepository.findByTemplateIdInOrderByTemplateIdAscSortOrderAscIdAsc(ids)) {
            result.computeIfAbsent(slot.getTemplateId(), key -> new ArrayList<>()).add(slot);
        }
        return result;
    }

    private void applyTemplate(ActivityTimetableTemplate entity, ActivityTimetableTemplateRequest request) {
        entity.setTemplateCode(required(request.getTemplateCode(), "课程表模板编码不能为空").toUpperCase(Locale.ROOT));
        entity.setTemplateName(required(request.getTemplateName(), "课程表模板名称不能为空"));
        entity.setStatus(defaultIfBlank(request.getStatus(), "ENABLED"));
        entity.setDescription(trimToNull(request.getDescription()));
    }

    private ActivityTimetableTemplate saveTemplate(ActivityTimetableTemplate entity) {
        try {
            return templateRepository.save(entity);
        } catch (DataIntegrityViolationException ex) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.RESOURCE_CONFLICT, "课程表模板编码已存在");
        }
    }

    private void replaceSlots(Long templateId, List<ActivityTimetableTemplateRequest.SlotRequest> requests) {
        List<ActivityTimetableTemplateRequest.SlotRequest> source = requests == null ? List.of() : requests;
        if (source.isEmpty()) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.INVALID_PARAM, "课程表模板至少需要一个时段");
        }
        slotRepository.deleteByTemplateId(templateId);
        List<ActivityTimetableSlot> slots = new ArrayList<>();
        int index = 1;
        for (ActivityTimetableTemplateRequest.SlotRequest request : source) {
            LocalTime start = request.getStartClock();
            LocalTime end = request.getEndClock();
            if (start == null || end == null || !end.isAfter(start)) {
                throw new BizException(HttpStatus.BAD_REQUEST,
                        ErrorCodes.INVALID_PARAM, "课程表时段开始和结束时间不合法");
            }
            ActivityTimetableSlot slot = new ActivityTimetableSlot();
            slot.setTemplateId(templateId);
            slot.setPeriodName(required(request.getPeriodName(), "时段分组不能为空"));
            slot.setSlotName(required(request.getSlotName(), "节次名称不能为空"));
            slot.setStartClock(start);
            slot.setEndClock(end);
            slot.setSortOrder(request.getSortOrder() == null ? index : request.getSortOrder());
            slot.setStatus(defaultIfBlank(request.getStatus(), "ENABLED"));
            slots.add(slot);
            index++;
        }
        slotRepository.saveAll(slots);
    }

    private TimetableTemplateView toView(ActivityTimetableTemplate template, List<ActivityTimetableSlot> slots) {
        TimetableTemplateView view = new TimetableTemplateView();
        view.setId(template.getId());
        view.setTemplateCode(template.getTemplateCode());
        view.setTemplateName(template.getTemplateName());
        view.setStatus(template.getStatus());
        view.setDescription(template.getDescription());
        view.setSlotCount(slots.size());
        view.setUpdatedAt(template.getUpdatedAt());
        view.setSlots(slots.stream().map(this::toSlotView).toList());
        return view;
    }

    private TimetableSlotView toSlotView(ActivityTimetableSlot slot) {
        TimetableSlotView view = new TimetableSlotView();
        view.setId(slot.getId());
        view.setTemplateId(slot.getTemplateId());
        view.setPeriodName(slot.getPeriodName());
        view.setSlotName(slot.getSlotName());
        view.setStartClock(slot.getStartClock());
        view.setEndClock(slot.getEndClock());
        view.setSortOrder(slot.getSortOrder());
        view.setStatus(slot.getStatus());
        return view;
    }

    private String required(String value, String message) {
        String normalized = trimToNull(value);
        if (normalized == null) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_PARAM, message);
        }
        return normalized;
    }

    private String defaultIfBlank(String value, String defaultValue) {
        String normalized = trimToNull(value);
        return normalized == null ? defaultValue : normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Data
    public static class TimetableTemplateView {
        private Long id;
        private String templateCode;
        private String templateName;
        private String status;
        private String description;
        private Integer slotCount;
        private java.time.LocalDateTime updatedAt;
        private List<TimetableSlotView> slots = new ArrayList<>();
    }

    @Data
    public static class TimetableSlotView {
        private Long id;
        private Long templateId;
        private String periodName;
        private String slotName;
        private LocalTime startClock;
        private LocalTime endClock;
        private Integer sortOrder;
        private String status;
    }
}
