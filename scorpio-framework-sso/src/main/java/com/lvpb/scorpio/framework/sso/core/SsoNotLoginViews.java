package com.lvpb.scorpio.framework.sso.core;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.NonNull;

/**
 * SSO Server {@code notLoginView} 协议响应（前后端分离默认 JSON）。
 *
 * <p>与全局 {@code SaTokenExceptionAdvice} 的 HTTP 401 区分：本响应由
 * {@code /sso/auth} 协议路径返回（通常 HTTP 200 + 业务未登录码），并带
 * {@code data.ssoNotLogin=true} 供前端识别应走 SSO 回流登录，而非普通业务 401。</p>
 *
 * @author lvpb
 * @since 2026-12-12
 */
public final class SsoNotLoginViews {

    /** data 标记键 */
    public static final String DATA_FLAG = "ssoNotLogin";

    private SsoNotLoginViews() {
    }

    /**
     * 默认未登录视图（ActionResult 对象，由 MVC 序列化为 JSON）。
     *
     * @return 协议 JSON 体
     */
    @NonNull
    public static ActionResult<Map<String, Object>> json() {
        Map<String, Object> data = new LinkedHashMap<>(2);
        data.put(DATA_FLAG, Boolean.TRUE);
        data.put("hint", "complete business login then retry /sso/auth");
        return ActionResult.build(
                CoreExceptionCode.UNAUTHORIZED.code(),
                "SSO 未登录：请先完成业务登录（合一 IdP 走 OAuth），再访问 /sso/auth",
                data);
    }
}
