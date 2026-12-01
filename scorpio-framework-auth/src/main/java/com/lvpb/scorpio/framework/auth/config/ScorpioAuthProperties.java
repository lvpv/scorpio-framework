package com.lvpb.scorpio.framework.auth.config;

import lombok.Data;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;
import com.lvpb.scorpio.framework.auth.enums.ClientType;

/**
 * auth 模块配置面（17 号规格 Q-A05）
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties("scorpio.auth")
public class ScorpioAuthProperties {

    /**
     * 增强层开关（标准形态——false=回退 Sa-Token 原生行为）
     */
    private boolean enabled = true;

    /**
     * 全局登录拦截（17 号 Q-A05① fail-safe 默认）：
     * true=除白名单外全部接口必须登录（漏保护端点=401 立刻暴露）；
     * false=仅注解鉴权（端点裸奔静默——安全不推荐但保留选择权）
     */
    private boolean globalCheck = true;

    /**
     * 业务追加放行路径（Ant 风格——追加于内置白名单后）
     */
    private List<String> excludeUrls = new ArrayList<>();

    /**
     * 权限来源双档（17 号 Q-A04②）：
     * session=登录时预载 SaSession（鉴权零查库——默认，权限变更需 kickout 刷新）；
     * provider=按需查 AuthProvider（实时性好——业务实现侧自缓存）
     */
    private PermissionSource permissionSource = PermissionSource.session;

    /**
     * 设备超时矩阵（17 号 Q-A05③——按 ClientType 差异化会话策略）
     *
     * <p>session=token 总有效期 / active=无操作失效（-1 不限制）。
     * 缺省条目走 Sa-Token 全局默认。</p>
     */
    private Map<String, DeviceTimeout> timeout = new java.util.HashMap<>();

    /**
     * 设备超时配置。
     */
    @Data
    public static class DeviceTimeout {
        /**
         * token 总有效期（秒）。语义（token-timeout 官方精读校准，v1.3）：
         * -1 = 跟随全局默认（sa-token.timeout，默认 30 天）不覆盖；正值 = 本设备档覆盖；
         * timeout 官方语义无法自动续签，续期走 renewTimeout；"永不过期"经全局 timeout=-1 配置
         */
        private long session = -1;
        /**
         * 无操作冻结（秒）。-1 = 跟随全局默认（active-timeout，默认不限制）不覆盖；
         * 正值 = 本设备档覆盖（autoRenew=true 下每次鉴权自动续签）
         */
        private long active = -1;
    }

    /**
     * 权限来源双档枚举
     */
    public enum PermissionSource {
        /** 登录时预载 SaSession——鉴权零查库 */
        session,
        /** 按需查 AuthProvider——实时性 */
        provider
    }
}
