package com.lvpb.scorpio.framework.core.page;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 分页请求，含页码/条数上限与排序白名单过滤。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@NoArgsConstructor
public class PageRequest {

    /** 每页条数上限（与 {@link CommonConstants#MAX_PAGE_SIZE} 同源） */
    public static final long MAX_PAGE_SIZE = CommonConstants.MAX_PAGE_SIZE;

    /** 页码（从 1 起） */
    private long pageNum = CommonConstants.MIN_PAGE_NUM;

    /** 每页条数 */
    private long pageSize = CommonConstants.DEFAULT_PAGE_SIZE;

    /** 排序字段列表；可空 */
    private List<SortField> sorts;

    /**
     * 构造分页请求。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 请求
     */
    public static PageRequest of(long pageNum, long pageSize) {
        PageRequest request = new PageRequest();
        request.setPageNum(pageNum);
        request.setPageSize(pageSize);
        return request;
    }

    /**
     * 安全页码（至少为最小页码）。
     *
     * @return 页码
     */
    @JsonIgnore
    public long getSafePageNum() {
        return Math.max(pageNum, CommonConstants.MIN_PAGE_NUM);
    }

    /**
     * 安全每页条数（落在默认～上限之间）。
     *
     * @return 每页条数
     */
    @JsonIgnore
    public long getSafePageSize() {
        if (pageSize < CommonConstants.MIN_PAGE_NUM) {
            return CommonConstants.DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, CommonConstants.MAX_PAGE_SIZE);
    }

    /**
     * 按白名单过滤后的排序列表。
     *
     * @param allowedFields 允许排序的字段名；空则返回空列表
     * @return 安全排序列表（永不为 null）
     */
    public List<SortField> getSafeSorts(@Nullable Set<String> allowedFields) {
        if (CollUtil.isEmpty(sorts) || CollUtil.isEmpty(allowedFields)) {
            return new ArrayList<>();
        }
        List<SortField> safe = new ArrayList<>(sorts.size());
        for (SortField sort : sorts) {
            if (ObjectUtil.isNotNull(sort)
                    && ObjectUtil.isNotNull(sort.getField())
                    && allowedFields.contains(sort.getField())) {
                safe.add(sort);
            }
        }
        return safe;
    }
}
