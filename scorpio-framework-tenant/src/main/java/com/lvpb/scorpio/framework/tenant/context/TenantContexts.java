package com.lvpb.scorpio.framework.tenant.context;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 租户上下文语义辅助（失败关闭等——不放在 core 薄槽）。
 *
 * @author lvpb
 * @since 2026-12-04
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TenantContexts {

    /**
     * 当前租户 ID，缺失即抛 {@link CoreExceptionCode#TENANT_REQUIRED}（失败关闭，不兜底）。
     *
     * @return 租户 ID
     */
    public static Long requireTenantId() {
        Long tenantId = TenantContext.getTenantId();
        if (Objects.isNull(tenantId)) {
            throw new BusinessException(CoreExceptionCode.TENANT_REQUIRED);
        }
        return tenantId;
    }
}
