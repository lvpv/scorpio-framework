package com.lvpb.scorpio.framework.core.page;

import cn.hutool.core.collection.CollUtil;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 分页结果。list 永不为 null。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@NoArgsConstructor
public class PageResult<T> {

    private long pageNum;
    private long pageSize;
    private long total;
    private List<T> list;
    private long totalPages;

    public static <T> PageResult<T> of(long pageNum, long pageSize, long total, List<T> list) {
        PageResult<T> result = new PageResult<>();
        result.setPageNum(pageNum);
        result.setPageSize(pageSize);
        result.setTotal(total);
        result.setList(CollUtil.isEmpty(list) ? new ArrayList<>() : list);
        result.setTotalPages(calcTotalPages(total, pageSize));
        return result;
    }

    public static <T> PageResult<T> empty(long pageNum, long pageSize) {
        return of(pageNum, pageSize, 0L, new ArrayList<>());
    }

    private static long calcTotalPages(long total, long pageSize) {
        if (pageSize <= 0L || total <= 0L) {
            return 0L;
        }
        return (total + pageSize - 1L) / pageSize;
    }
}
