package com.lvpb.scorpio.example.lowcodeslice;

import com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.datasource.manager.DataSourceScope;
import com.lvpb.scorpio.framework.datasource.manager.DynamicDataSourceManager;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台库路由探针：解析 SPI → DataSourceScope，不把租户表拉进 L1。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/ds")
public class PlatformDsController {

    /** 租户→dsKey 解析 */
    private final TenantDsResolver tenantDsResolver;

    /** 动态数据源管理器 */
    private final DynamicDataSourceManager dataSourceManager;

    /**
     * @param tenantDsResolver  平台 SPI 实现
     * @param dataSourceManager 动态数据源管理器
     */
    public PlatformDsController(TenantDsResolver tenantDsResolver,
            DynamicDataSourceManager dataSourceManager) {
        this.tenantDsResolver = tenantDsResolver;
        this.dataSourceManager = dataSourceManager;
    }

    /**
     * 按请求头 X-Tenant-Key 切库并回显当前路由与已注册源。
     *
     * @param tenantKey 租户标识头，可缺省
     * @return 当前 peek key、解析结果与源清单
     */
    @GetMapping("/route")
    public ActionResult<Map<String, Object>> route(
            @RequestHeader(value = "X-Tenant-Key", required = false) @Nullable String tenantKey) {
        String resolved = tenantDsResolver.resolve(tenantKey);
        String target = resolved == null ? "master" : resolved;
        try (DataSourceScope scope = DataSourceScope.use(target)) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("tenantKey", tenantKey);
            body.put("resolvedDs", resolved);
            body.put("activeDs", DynamicDataSourceContextHolder.peek());
            body.put("registered", new TreeSet<>(dataSourceManager.listDataSourceKeys()));
            return ActionResult.success(body);
        }
    }
}
