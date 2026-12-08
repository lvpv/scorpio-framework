package com.lvpb.scorpio.framework.auth.constant;

import cn.dev33.satoken.util.SaTokenConsts;

/**
 * auth Filter 顺序。
 *
 * <p>必须排在官方 {@code SaTokenContextFilter}（
 * {@link SaTokenConsts#SA_TOKEN_CONTEXT_FILTER_ORDER}=-104）之后，
 * 否则 {@code SaHolder}/{@code SaRouter} 会报「上下文尚未初始化」。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class AuthFilterOrders {

    /** IP 管控：紧跟上下文过滤器 */
    public static final int IP_ACCESS = SaTokenConsts.SA_TOKEN_CONTEXT_FILTER_ORDER + 4;

    /** 全局门禁（Policy / ApiKey） */
    public static final int SA_SERVLET = SaTokenConsts.SA_TOKEN_CONTEXT_FILTER_ORDER + 5;

    /** 身份写入 */
    public static final int EXECUTE_IDENTITY = SaTokenConsts.SA_TOKEN_CONTEXT_FILTER_ORDER + 6;

    private AuthFilterOrders() {
    }
}
