package com.lvpb.scorpio.framework.test.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.tenant.config.ScorpioTenantProperties;
import com.lvpb.scorpio.framework.tenant.enums.TenantIsolationMode;
import com.lvpb.scorpio.framework.tenant.exception.TenantReason;
import com.lvpb.scorpio.framework.tenant.resolver.TenantIsolationResolver;
import org.junit.jupiter.api.Test;

/**
 * tenant 契约：SCHEMA fail-fast；FIELD 为缺省隔离模式。
 *
 * @author lvpb
 * @since 2026-11-27
 */
class TenantUnitTests {

    /** 全局 SCHEMA 配置启动即失败 */
    @Test
    void schemaModeFailsFast() {
        ScorpioTenantProperties properties = new ScorpioTenantProperties();
        properties.setIsolationMode(TenantIsolationMode.SCHEMA);
        TenantIsolationResolver resolver = new TenantIsolationResolver(properties, null);
        assertThatThrownBy(() -> resolver.resolve(7L))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(TenantReason.SCHEMA_MODE_NOT_SUPPORTED);
    }

    /** 缺省模式为 FIELD */
    @Test
    void defaultIsolationIsField() {
        ScorpioTenantProperties properties = new ScorpioTenantProperties();
        TenantIsolationResolver resolver = new TenantIsolationResolver(properties, null);
        assertThat(resolver.resolve(7L)).isEqualTo(TenantIsolationMode.FIELD);
    }
}
