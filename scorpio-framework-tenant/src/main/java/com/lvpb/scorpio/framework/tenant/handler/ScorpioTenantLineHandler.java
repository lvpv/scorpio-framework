package com.lvpb.scorpio.framework.tenant.handler;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.tenant.config.ScorpioTenantProperties;
import com.lvpb.scorpio.framework.tenant.spi.PolicyTenantDecider;
import java.util.Objects;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 租户行级条件处理器，也是严格度的唯一判定点。
 *
 * <p>{@link #getTenantId()}：</p>
 * <ul>
 *   <li>有租户上下文时使用该租户 ID；</li>
 *   <li>{@code multi-tenant=true}（默认）：无上下文抛 {@code TENANT_REQUIRED}，避免异步线程丢失租户后写入平台租户；</li>
 *   <li>{@code multi-tenant=false}：无上下文使用平台租户 {@code 1}。</li>
 * </ul>
 *
 * <p>Filter 不重复这套严格度。{@code policyTenantDecider} 可空。
 * {@code needTenant=false} 且没有租户上下文时跳过该表的租户条件；有上下文时仍按租户隔离。
 * 列名固定 {@code tenant_id}。是否改写由表是否继承租户实体决定，见 {@link TenantEntityTableScanner}。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class ScorpioTenantLineHandler implements TenantLineHandler {

    /**
     * 租户列名（固定——低代码平台 DDL 模板统一，不做配置面）
     */
    private static final String TENANT_ID_COLUMN = "tenant_id";

    /**
     * 模块配置面（multi-tenant 开关）
     */
    private final ScorpioTenantProperties properties;

    /**
     * 租户表扫描器（继承判定）
     */
    private final TenantEntityTableScanner tableScanner;

    /**
     * 策略租户判读器（可空——policy 缺席时无 Bean，消费端接线）
     */
    private final @Nullable PolicyTenantDecider policyTenantDecider;

    /**
     * 构造注入。
     *
     * @param properties           模块配置面（非 null）
     * @param tableScanner          租户表扫描器（非 null）
     * @param policyTenantDecider   策略租户判读器（可空——policy 缺席原语义）
     */
    public ScorpioTenantLineHandler(@NonNull ScorpioTenantProperties properties,
                                    @NonNull TenantEntityTableScanner tableScanner,
                                    @Nullable PolicyTenantDecider policyTenantDecider) {
        this.properties = properties;
        this.tableScanner = tableScanner;
        this.policyTenantDecider = policyTenantDecider;
    }

    /**
     * 租户 ID 的 SQL 表达式。无上下文时按 multi-tenant 抛错或回落平台租户。
     *
     * @return 租户 ID 表达式
     */
    @Override
    public Expression getTenantId() {
        Long tenantId = TenantContext.getTenantId();
        // 热路径：读取 ThreadLocal，保留原始判空。
        if (tenantId != null) {
            return new LongValue(tenantId);
        }
        if (properties.isMultiTenant()) {
            throw new BusinessException(CoreExceptionCode.TENANT_REQUIRED);
        }
        return new LongValue(CommonConstants.PLATFORM_TENANT_ID);
    }

    /**
     * 租户列名（固定 tenant_id）。
     *
     * @return 列名
     */
    @Override
    public String getTenantIdColumn() {
        return TENANT_ID_COLUMN;
    }

    /**
     * 表过滤（继承判定法）：不在租户表集合即忽略改写。
     *
     * <p>policy 接线：needTenant=false 且无租户上下文 → 跳过改写
     * （本表忽略后 getTenantId 不被调——TENANT_REQUIRED 强制校验自然不抛，
     * 亦不注入平台租户防串台）。有租户上下文照常隔离（透传解析语义）。</p>
     *
     * @param tableName SQL 中的表名
     * @return true 表示忽略
     */
    @Override
    public boolean ignoreTable(String tableName) {
        // 越租户豁免（@IgnoreTenant / TenantIgnoreScope 的唯一行级消费点）
        if (TenantContext.isIgnore()) {
            return true;
        }
        // policy needTenant=false + 无租户上下文：跳过租户改写
        // 热路径：读取 ThreadLocal，保留原始判空。
        if (TenantContext.getTenantId() == null
                && Objects.nonNull(policyTenantDecider)
                && Boolean.FALSE.equals(policyTenantDecider.needTenant())) {
            return true;
        }
        return !tableScanner.isTenantTable(tableName);
    }
}
