package com.reporadar.common.api;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 分页返回结构。
 */
@Data
@Schema(description = "分页返回结构")
public class PageResult<T> {

    @Schema(description = "总记录数", example = "128")
    private long total;

    @Schema(description = "当前页码，从 1 开始", example = "1")
    private long page;

    @Schema(description = "每页条数", example = "20")
    private long size;

    @Schema(description = "当前页数据")
    private List<T> records;

    public static <T> PageResult<T> of(long total, long page, long size, List<T> records) {
        PageResult<T> r = new PageResult<>();
        r.setTotal(total);
        r.setPage(page);
        r.setSize(size);
        r.setRecords(records);
        return r;
    }
}
