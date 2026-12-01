package com.lvpb.scorpio.framework.test.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.core.page.PageRequest;
import com.lvpb.scorpio.framework.core.page.PageResult;
import com.lvpb.scorpio.framework.core.page.SortField;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 分页契约：安全页码/条数、排序白名单、空 list。
 *
 * @author lvpb
 * @since 2026-11-27
 */
class PageContractTests {

    /** 非法页码与超大 pageSize 被修正 */
    @Test
    void safePageBounds() {
        PageRequest request = PageRequest.of(0, 9999);
        assertThat(request.getSafePageNum()).isEqualTo(1L);
        assertThat(request.getSafePageSize()).isEqualTo(500L);
    }

    /** 排序白名单过滤非法字段 */
    @Test
    void safeSortsFilterUnknownFields() {
        PageRequest request = PageRequest.of(1, 10);
        request.setSorts(List.of(SortField.asc("name"), SortField.desc("hack")));
        assertThat(request.getSafeSorts(Set.of("name")))
                .extracting(SortField::getField)
                .containsExactly("name");
    }

    /** 空分页 list 非 null，totalPages 正确 */
    @Test
    void pageResultNeverNullList() {
        PageResult<String> empty = PageResult.empty(1, 10);
        assertThat(empty.getList()).isEmpty();
        assertThat(empty.getTotalPages()).isZero();

        PageResult<String> page = PageResult.of(1, 10, 25, List.of("a"));
        assertThat(page.getTotalPages()).isEqualTo(3L);
        assertThat(page.getList()).containsExactly("a");
    }
}
