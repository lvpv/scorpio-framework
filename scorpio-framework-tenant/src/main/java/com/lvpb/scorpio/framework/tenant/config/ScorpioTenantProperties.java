package com.lvpb.scorpio.framework.tenant.config;

import com.lvpb.scorpio.framework.tenant.enums.TenantIsolationMode;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * tenant 模块配置面（16 号规格 Q-T02/Q-T08）
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties("scorpio.tenant")
public class ScorpioTenantProperties {

    /**
     * 增强层开关（标准形态：默认开；false=模块增强退场——被传递引入的逃生门）
     */
    private boolean enabled = true;

    /**
     * 是否开启多租户（默认开启，用户裁决肯定式命名）：
     * true=多租户严格（无租户上下文抛 TENANT_REQUIRED——异步丢失防静默污染）；
     * false=单租户兜底（无上下文归平台租户 1——数据恒带租户标记，未来开多租户零迁移）
     */
    private boolean multiTenant = true;

    /**
     * 隔离模式（语义：未声明模式租户的<b>全局默认</b>——租户级覆盖经
     * TenantInfo.isolationMode 声明，唯一判定点 TenantIsolationResolver）
     */
    private TenantIsolationMode isolationMode = TenantIsolationMode.FIELD;

    /**
     * Dev 联调 Header 解析通道（16 号 Q-T08 安全红线）：<b>仅开发环境显式开启</b>——
     * 生产绝不开启（外部伪造头越权）。F3-auth 落地前的租户模拟联调通道。
     */
    private boolean devHeaderResolverEnabled = false;
}
