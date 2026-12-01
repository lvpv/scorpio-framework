package com.lvpb.scorpio.framework.tenant.resolver;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.tenant.config.ScorpioTenantProperties;
import com.lvpb.scorpio.framework.tenant.enums.TenantIsolationMode;
import com.lvpb.scorpio.framework.tenant.exception.TenantReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.tenant.spi.TenantInfo;
import com.lvpb.scorpio.framework.tenant.spi.TenantProvider;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 租户隔离模式解析器——<b>模式判定唯一判定点</b>（16 号规格 Q-T02 覆盖机制）
 *
 * <p>解析优先级两级：{@code 租户声明（TenantInfo.isolationMode 非空）> 全局默认
 * （yml isolation-mode）}。三个消费方（RoutingFilter/开通链/SCHEMA 拦截）
 * 全部经本解析器——无第二套判定。</p>
 *
 * <p>SCHEMA 值在单点拦截：租户声明或全局默认为 SCHEMA → fail-fast
 * （10020050102——16 号 Q-T06 契约预留）。</p>
 *
 * @author lvpb
 */
public class TenantIsolationResolver {

    /**
     * 模块配置面（全局默认值来源）
     */
    private final ScorpioTenantProperties properties;

    /**
     * 租户元数据提供者（可空——FIELD 模式可不注册；判空跳过租户声明级）
     */
    private final @Nullable TenantProvider tenantProvider;

    /**
     * 构造注入。
     *
     * @param properties      模块配置面（非 null）
     * @param tenantProvider  租户提供者（可空——未注册时租户声明级覆盖不可用，
     *                         全部走全局默认）
     */
    public TenantIsolationResolver(@NonNull ScorpioTenantProperties properties,
                                   @Nullable TenantProvider tenantProvider) {
        this.properties = properties;
        this.tenantProvider = tenantProvider;
    }

    /**
     * 解析租户的隔离模式（唯一判定入口）。
     *
     * @param tenantId 租户 ID（可空——空返回全局默认）
     * @return 隔离模式（永不为 null）
     */
    public TenantIsolationMode resolve(@Nullable Long tenantId) {
        TenantIsolationMode declared = resolveDeclared(tenantId);
        TenantIsolationMode mode = ObjectUtil.defaultIfNull(declared, properties.getIsolationMode());
        if (mode == TenantIsolationMode.SCHEMA) {
            throw new FrameworkException(TenantReason.SCHEMA_MODE_NOT_SUPPORTED);
        }
        return mode;
    }

    /**
     * 租户声明级覆盖查询（不含全局默认兜底，不含 SCHEMA 拦截——内部用）。
     *
     * @param tenantId 租户 ID
     * @return 租户声明的模式；未声明/无法查询返回 null
     */
    @Nullable
    public TenantIsolationMode resolveDeclared(@Nullable Long tenantId) {
        if (ObjectUtil.isNull(tenantId) || ObjectUtil.isNull(tenantProvider)) {
            return null;
        }
        TenantInfo info = tenantProvider.findById(tenantId);
        return ObjectUtil.isNotNull(info) ? info.isolationMode() : null;
    }
}
