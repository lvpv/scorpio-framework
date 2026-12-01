package com.lvpb.scorpio.example.genericdatapermission;

import com.lvpb.scorpio.framework.datapermission.expression.SqlPredicate;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeConfigProvider;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeTableConfig;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeUserProvider;
import com.lvpb.scorpio.framework.datapermission.spi.OrgClosureProvider;
import com.lvpb.scorpio.framework.datapermission.spi.RegionProvider;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 示例四 SPI（内存桩——组织/区划表在 L2）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Configuration
public class DemoDataScopeSpis {

    /**
     * @return 表配置：仅 demo_order 登记 create_by
     */
    @Bean
    public DataScopeConfigProvider dataScopeConfigProvider() {
        return tableName -> "demo_order".equalsIgnoreCase(tableName)
                ? new DataScopeTableConfig("demo_order", "create_by", null, null, null)
                : null;
    }

    /**
     * @return 用户范围：SELF
     */
    @Bean
    public DataScopeUserProvider dataScopeUserProvider() {
        return userId -> List.of(new DataScopeUserProvider.DataScope(3, null, null));
    }

    /**
     * @return 部门闭包桩
     */
    @Bean
    public OrgClosureProvider orgClosureProvider() {
        return (orgIds, column) -> {
            Collection<Long> ids = orgIds == null ? List.of() : orgIds;
            return SqlPredicate.in(column, ids);
        };
    }

    /**
     * @return 区划桩
     */
    @Bean
    public RegionProvider regionProvider() {
        return (regionCode, level) -> regionCode == null ? Set.of() : Set.of(regionCode);
    }
}
