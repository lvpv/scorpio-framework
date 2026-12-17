package com.lvpb.scorpio.framework.tenant.config;

import com.lvpb.scorpio.framework.tenant.enums.TenantIsolationMode;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * tenant 模块配置面
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties("scorpio.tenant")
public class ScorpioTenantProperties {

    /**
     * 增强层开关（标准形态：默认开；false=模块增强退场——被传递引入的逃生门）
     */
    private boolean enabled = true;

    /**
     * 是否开启多租户（默认开启，肯定式命名）：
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
     * 开发环境用请求头模拟租户。外部伪造头即可越权，生产环境不要开启。
     */
    private boolean devHeaderResolverEnabled = false;
}
