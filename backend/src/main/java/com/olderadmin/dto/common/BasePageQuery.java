package com.olderadmin.dto.common;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
public class BasePageQuery {

    @Min(value = 1, message = "页码必须大于 0")
    private Integer page = 1;

    @Min(value = 1, message = "每页条数必须大于 0")
    @Max(value = 200, message = "每页条数不能超过 200")
    private Integer pageSize;

    @Min(value = 1, message = "每页条数必须大于 0")
    @Max(value = 200, message = "每页条数不能超过 200")
    private Integer size = 10;

    public int currentPage() {
        return page == null ? 1 : page;
    }

    public int currentPageSize() {
        if (pageSize != null) {
            return pageSize;
        }
        if (size != null) {
            return size;
        }
        return 10;
    }
}
