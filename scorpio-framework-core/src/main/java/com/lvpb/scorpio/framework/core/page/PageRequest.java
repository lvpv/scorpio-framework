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

    public static final long MAX_PAGE_SIZE = CommonConstants.MAX_PAGE_SIZE;

    private long pageNum = CommonConstants.MIN_PAGE_NUM;
    private long pageSize = CommonConstants.DEFAULT_PAGE_SIZE;
    private List<SortField> sorts;

    public static PageRequest of(long pageNum, long pageSize) {
        PageRequest request = new PageRequest();
        request.setPageNum(pageNum);
        request.setPageSize(pageSize);
        return request;
    }

    @JsonIgnore
    public long getSafePageNum() {
        return Math.max(pageNum, CommonConstants.MIN_PAGE_NUM);
    }

    @JsonIgnore
    public long getSafePageSize() {
        if (pageSize < CommonConstants.MIN_PAGE_NUM) {
            return CommonConstants.DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, CommonConstants.MAX_PAGE_SIZE);
    }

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
