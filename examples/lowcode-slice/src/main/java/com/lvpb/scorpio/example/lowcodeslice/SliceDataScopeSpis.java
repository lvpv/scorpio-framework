package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.datapermission.expression.SqlPredicate;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeConfigProvider;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeTableConfig;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeUserProvider;
import com.lvpb.scorpio.framework.datapermission.spi.OrgClosureProvider;
import com.lvpb.scorpio.framework.datapermission.spi.RegionProvider;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 切片四 SPI 内存桩（组织闭包/区划表在 L2 platform-system）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Configuration
public class SliceDataScopeSpis {

    /**
     * @return 表配置
     */
    @Bean
    public DataScopeConfigProvider dataScopeConfigProvider() {
        return tableName -> "platform_form_row".equalsIgnoreCase(tableName)
                ? new DataScopeTableConfig("platform_form_row", "create_by", "org_id", "tenant_id", null)
                : null;
    }

    /**
     * @return 用户范围 SELF
     */
    @Bean
    public DataScopeUserProvider dataScopeUserProvider() {
        return userId -> List.of(new DataScopeUserProvider.DataScope(3, null, null));
    }

    /**
     * @return 部门闭包
     */
    @Bean
    public OrgClosureProvider orgClosureProvider() {
        return (orgIds, column) -> {
            Collection<Long> ids = orgIds == null ? List.of() : orgIds;
            return SqlPredicate.in(column, ids);
        };
    }

    /**
     * @return 区划
     */
    @Bean
    public RegionProvider regionProvider() {
        return (regionCode, level) -> regionCode == null ? Set.of() : Set.of(regionCode);
    }
}
