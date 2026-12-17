package com.lvpb.scorpio.framework.core.page;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 分页结果。list 永不为 null。
 *
 * @param <T> 行数据类型
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@NoArgsConstructor
public class PageResult<T> {

    /** 当前页码 */
    private long pageNum;

    /** 每页条数 */
    private long pageSize;

    /** 总记录数 */
    private long total;

    /** 当前页数据；永不为 null */
    private List<T> list;

    /** 总页数 */
    private long totalPages;

    /**
     * 构造分页结果。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @param total    总记录数
     * @param list     当前页数据；null/空 → 空列表
     * @param <T>      行类型
     * @return 结果
     */
    public static <T> PageResult<T> of(long pageNum, long pageSize, long total, List<T> list) {
        PageResult<T> result = new PageResult<>();
        result.setPageNum(pageNum);
        result.setPageSize(pageSize);
        result.setTotal(total);
        result.setList((Objects.isNull(list) || list.isEmpty()) ? new ArrayList<>() : list);
        result.setTotalPages(calcTotalPages(total, pageSize));
        return result;
    }

    /**
     * 空分页结果。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @param <T>      行类型
     * @return 空结果
     */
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
