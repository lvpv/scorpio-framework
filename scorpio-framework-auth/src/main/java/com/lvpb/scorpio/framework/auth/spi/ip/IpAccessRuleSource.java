package com.lvpb.scorpio.framework.auth.spi.ip;

import java.util.List;
import org.jspecify.annotations.NonNull;

/**
 * IP 访问规则源 SPI（可选——未注册则零开销全放行）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface IpAccessRuleSource {

    /**
     * 加载当前生效规则集。
     *
     * @return 规则集（永不 null；空集=全放行）
     */
    @NonNull
    IpRules load();

    /**
     * @param rules 规则清单（按序匹配，命中即返回；DENY 优先于未命中的放行）
     */
    record IpRules(@NonNull List<IpRule> rules) {

        /**
         * 该 IP 是否放行。
         *
         * @param ip IP
         * @return 是否成立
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
     * @param pattern IP / 前缀通配（如 {@code 10.0.8.*}）
     * @param action  命中动作
     */
    record IpRule(@NonNull String pattern, @NonNull Action action) {

        /**
         * 该 IP 是否命中规则。
         *
         * @param ip IP
         * @return 是否成立
         */
        public boolean matches(@NonNull String ip) {
            if (pattern.contains("*")) {
                return ip.startsWith(pattern.substring(0, pattern.indexOf('*')));
            }
            return pattern.equals(ip);
        }
    }

    enum Action {
        ALLOW,
        DENY
    }
}
