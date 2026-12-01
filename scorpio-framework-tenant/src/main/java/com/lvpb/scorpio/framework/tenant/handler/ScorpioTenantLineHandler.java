package com.lvpb.scorpio.framework.tenant.handler;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.tenant.config.ScorpioTenantProperties;
import com.lvpb.scorpio.framework.tenant.spi.PolicyTenantDecider;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 租户行级处理器（16 号规格 Q-T04①——双严格度的唯一裁决点）
 *
 * <p><b>getTenantId 双严格度</b>（Q-T02 翻案裁决的执行位置）：</p>
 * <ul>
 *   <li>有租户上下文 → 实际值；</li>
 *   <li><b>multi-tenant=true（默认）</b>：无上下文抛 {@code TENANT_REQUIRED}
 *       （core 钉死码）——异步线程租户丢失在此快速暴露，防静默污染平台租户；</li>
 *   <li><b>multi-tenant=false</b>：无上下文兜底 {@code PLATFORM_TENANT_ID(1)}
 *       ——单租户形态，数据恒带租户标记（未来开多租户零迁移）。</li>
 * </ul>
 *
 * <p><b>严格度单一判定点纪律</b>：Filter 层不重复实现本语义（16 号 Q-T08③）——
 * 本类是唯一执行双严格度的位置。</p>
 *
 * <p><b>policy 接线</b>（26 号 Q-C 裁决——消费端改造）：needTenant=false 且无
 * 租户上下文 → 本表跳过租户改写（既不抛 TENANT_REQUIRED 也不注入平台租户——
 * 匿名公开接口公开数据裸改，防平台租户串台）。有租户上下文时照常隔离
 * （透传解析语义——TenantWebFilter 不动）。decider 可空：policy 缺席原语义。</p>
 *
 * <p>租户列名固定 {@code tenant_id}（零配置——DDL 模板纪律保证一致性）；
 * 表过滤经 {@link TenantEntityTableScanner} 继承判定（Q-T04②）。</p>
 *
 * @author lvpb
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
     * 策略租户判读器（可空——policy 缺席时无 Bean，26 号消费端接线）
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
     * 租户 ID 的 SQL 表达式（双严格度唯一裁决点）。
     *
     * @return 租户 ID 表达式
     */
    @Override
    public Expression getTenantId() {
        Long tenantId = TenantContext.getTenantId();
        if (ObjectUtil.isNotNull(tenantId)) {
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
     * <p>policy 接线（26 号 Q-C）：needTenant=false 且无租户上下文 → 跳过改写
     * （本表忽略后 getTenantId 不被调——TENANT_REQUIRED 强制校验自然不抛，
     * 亦不注入平台租户防串台）。有租户上下文照常隔离（透传解析语义）。</p>
     *
     * @param tableName SQL 中的表名
     * @return true 表示忽略
     */
    @Override
    public boolean ignoreTable(String tableName) {
        // 越租户豁免（@IgnoreTenant/TenantContext.ignore() 的唯一行级消费点——Q-T04③）
        if (TenantContext.isIgnore()) {
            return true;
        }
        // policy needTenant=false + 无租户上下文：跳过租户改写
        if (ObjectUtil.isNull(TenantContext.getTenantId())
                && ObjectUtil.isNotNull(policyTenantDecider)
                && Boolean.FALSE.equals(policyTenantDecider.needTenant())) {
            return true;
        }
        return !tableScanner.isTenantTable(tableName);
    }
}
