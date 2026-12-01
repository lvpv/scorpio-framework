package com.lvpb.scorpio.example.genericdatapermission;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.datapermission.spi.DataScopeConfigProvider;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeUserProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 datapermission：四 SPI 在场 + 表配置可查。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericDatapermissionIT {

    /** 表配置 SPI */
    @Autowired
    private DataScopeConfigProvider configProvider;

    /** 用户范围 SPI */
    @Autowired
    private DataScopeUserProvider userProvider;

    /** demo_order 已登记；未知表 null→DENY 策略 */
    @Test
    void tableConfigPresentForDemoOrder() {
        assertThat(configProvider.findByTableName("demo_order")).isNotNull();
        assertThat(configProvider.findByTableName("demo_order").userIdColumn()).isEqualTo("create_by");
        assertThat(configProvider.findByTableName("secret")).isNull();
    }

    /** 用户范围返回 SELF(3) */
    @Test
    void userScopesDefaultToSelf() {
        assertThat(userProvider.loadScopes(1L)).hasSize(1);
        assertThat(userProvider.loadScopes(1L).getFirst().code()).isEqualTo(3);
    }
}
