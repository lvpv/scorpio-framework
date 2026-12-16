package com.lvpb.scorpio.framework.mybatis.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lvpb.scorpio.framework.core.page.PageRequest;
import com.lvpb.scorpio.framework.core.page.PageResult;
import org.junit.jupiter.api.Test;

class PageConvertTest {

    @Test
    void toPageNullRequestStillSafe() {
        Page<Object> page = PageConvert.toPage(null, null);
        assertThat(page.getCurrent()).isPositive();
        assertThat(page.getSize()).isPositive();
    }

    @Test
    void toResultNullPageIsEmpty() {
        PageResult<Object> result = PageConvert.toResult(null);
        assertThat(result.getList()).isEmpty();
        assertThat(result.getTotal()).isZero();
    }

    @Test
    void toPageHonorsRequest() {
        PageRequest request = new PageRequest();
        request.setPageNum(2);
        request.setPageSize(10);
        Page<Object> page = PageConvert.toPage(request, null);
        assertThat(page.getCurrent()).isEqualTo(2);
        assertThat(page.getSize()).isEqualTo(10);
    }
}
