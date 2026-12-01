package com.lvpb.scorpio.example.lowcodeslice;

import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 切片用内存映射：模拟平台把租户归属数据源灌进运行时。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class MapTenantDsResolver implements TenantDsResolver {

    /** 演示映射：tenant demo → tenant_demo 源 */
    private final Map<String, String> mapping = Map.of("demo", "tenant_demo");

    /**
     * {@inheritDoc}
     */
    @Override
    @Nullable
    public String resolve(@Nullable String tenantKey) {
        if (tenantKey == null || tenantKey.isBlank()) {
            return null;
        }
        return mapping.get(tenantKey.trim());
    }
}
