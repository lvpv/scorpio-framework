package com.lvpb.scorpio.framework.auth.constant;

import org.springframework.core.Ordered;

/**
 * auth Filter 顺序（相对 web ExceptionTranslation = HIGHEST+11）。
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class AuthFilterOrders {

    /** IP 管控：登录过滤器之前 */
    public static final int IP_ACCESS = Ordered.HIGHEST_PRECEDENCE + 12;

    /** 全局登录 */
    public static final int SA_SERVLET = Ordered.HIGHEST_PRECEDENCE + 13;

    /** 身份写入 */
    public static final int EXECUTE_IDENTITY = Ordered.HIGHEST_PRECEDENCE + 14;

    private AuthFilterOrders() {
    }
}
