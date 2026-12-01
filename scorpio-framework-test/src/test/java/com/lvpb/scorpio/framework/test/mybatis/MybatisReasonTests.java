package com.lvpb.scorpio.framework.test.mybatis;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.mybatis.exception.MybatisReason;
import org.junit.jupiter.api.Test;

/**
 * mybatis 机制原因走 FrameworkException，无 11 位码。
 *
 * @author lvpb
 * @since 2026-11-27
 */
class MybatisReasonTests {

    /** 机制失败携带 module/reason */
    @Test
    void reasonIsFrameworkLayer() {
        FrameworkException ex = new FrameworkException(MybatisReason.DATASOURCE_MISSING);
        assertThat(ex.getReason().module()).isEqualTo("mybatis");
        assertThat(ex.getReason().reason()).isEqualTo("DATASOURCE_MISSING");
    }
}
