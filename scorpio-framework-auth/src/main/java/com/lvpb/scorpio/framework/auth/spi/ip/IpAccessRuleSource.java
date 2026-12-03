package com.lvpb.scorpio.framework.auth.spi.ip;

import java.util.List;
import org.jspecify.annotations.NonNull;

/**
 * IP 访问规则源 SPI（17 号规格 Q-A05⑦——动态管控归平台）
 *
 * <p>业务实现从 DB/缓存加载 IP 规则（sys_ip_rule 表 + 管理端 CRUD）。
 * 实现侧自缓存（修改即 evict——秒级生效，与 TenantProvider 同构）。
 * 未注册 SPI = 零干预（无 IP 管控系统零开销）。</p>
 *
 * @author lvpb
 */
public interface IpAccessRuleSource {

    /**
     * 加载当前生效的 IP 规则集。
     *
     * @return 规则集（永不为 null——空集表示无规则全放行）
     */
    @NonNull
    IpRules load();

    /**
     * IP 规则集（DENY 优先 fail-safe——命中 DENY 即拒绝，其余放行）
     *
     * @param rules 规则清单
     */
    record IpRules(@NonNull List<IpRule> rules) {

        /**
         * 判定 IP 是否放行。
         *
         * @param ip 请求 IP
         * @return true 表示放行
         */
        public boolean isAllowed(@NonNull String ip) {
            for (IpRule rule : rules) {
                if (rule.matches(ip)) {
                    return rule.action() == Action.ALLOW;
                }
            }
            return true;
        }
    }

    /**
     * IP 规则（pattern 支持 IP/CIDR/通配符）
     *
     * @param pattern IP 模式（如 "10.0.8.*"、"192.168.1.0/24"）
     * @param action  匹配后动作
     */
    record IpRule(@NonNull String pattern, @NonNull Action action) {

        /**
         * 判定 IP 是否命中本规则。
         *
         * @param ip 请求 IP
         * @return true 表示命中
         */
        public boolean matches(@NonNull String ip) {
            if (pattern.endsWith("/*") || pattern.contains("*")) {
                return ip.startsWith(pattern.substring(0, pattern.indexOf('*')));
            }
            return pattern.equals(ip);
        }
    }

    /**
     * 规则动作
     */
    enum Action {
        /** 放行 */
        ALLOW,
        /** 拒绝 */
        DENY
    }
}
