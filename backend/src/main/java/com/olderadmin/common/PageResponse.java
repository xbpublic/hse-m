package com.olderadmin.common;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import org.springframework.data.domain.Page;

import java.util.List;

@Data
@Builder
@AllArgsConstructor
public class PageResponse<T> {
    private List<T> records;
    private long total;
    private int page;
    private int size;
    private int pageSize;

    public static <T> PageResponse<T> from(Page<T> pageData) {
        return PageResponse.<T>builder()
                .records(pageData.getContent())
                .total(pageData.getTotalElements())
                .page(pageData.getNumber() + 1)
                .size(pageData.getSize())
                .pageSize(pageData.getSize())
                .build();
    }

    public int getSize() {
        return size > 0 ? size : pageSize;
    }

    public int getPageSize() {
        return pageSize > 0 ? pageSize : size;
    }
}
