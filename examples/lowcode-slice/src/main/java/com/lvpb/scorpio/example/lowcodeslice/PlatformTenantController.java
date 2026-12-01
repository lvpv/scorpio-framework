package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.tenant.enums.TenantIsolationMode;
import com.lvpb.scorpio.framework.tenant.resolver.TenantIsolationResolver;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台租户探针：上下文由 Filter/SPI 灌入，成员表不在 L1。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/tenant")
public class PlatformTenantController {

    /** 隔离模式解析器 */
    private final TenantIsolationResolver isolationResolver;

    /**
     * @param isolationResolver 隔离模式解析器
     */
    public PlatformTenantController(TenantIsolationResolver isolationResolver) {
        this.isolationResolver = isolationResolver;
    }

    /**
     * 回显当前租户与隔离模式。
     *
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe() {
        Long tenantId = TenantContext.getTenantId();
        TenantIsolationMode mode = isolationResolver.resolve(tenantId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenantId", tenantId);
        body.put("isolationMode", mode.name());
        return ActionResult.success(body);
    }
}
