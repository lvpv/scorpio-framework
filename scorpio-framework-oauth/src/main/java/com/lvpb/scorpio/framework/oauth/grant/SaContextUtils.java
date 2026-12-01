package com.lvpb.scorpio.framework.oauth.grant;

import cn.hutool.core.util.ObjectUtil;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.exception.SaTokenContextException;
import cn.hutool.core.util.StrUtil;
import org.jspecify.annotations.Nullable;

/**
 * Grant Handler 请求上下文工具（oauth.grant 包级——三 Handler 共用）。
 *
 * <p><b>容错语义</b>（2026-11-01 单测实测踩坑）：{@code SaHolder.getRequest()}
 * 在无 HTTP 上下文场景（单元测试/定时任务内联调用）抛
 * {@link SaTokenContextException}——审计载荷（ip/ua）为增强信息，
 * 取不到时静默降级 null，不阻断校验链。</p>
 *
 * @author lvpb
 */
final class SaContextUtils {

    private SaContextUtils() {
    }

    /**
     * 安全读取请求头（无上下文返回 null——审计载荷降级）。
     *
     * @param name 头名
     * @return 头值；无 HTTP 上下文时 null
     */
    static @Nullable String safeHeader(String name) {
        try {
            return StrUtil.emptyToNull(SaHolder.getRequest().getHeader(name));
        } catch (SaTokenContextException e) {
            return null;
        }
    }

    /**
     * 安全读取来源 IP（X-Forwarded-For 优先——组件 SaRequest 无 getClientIP API，同
     * doLoginHandle 保守取值姿势；无上下文返回 null）。
     *
     * @return IP；无上下文时 null
     */
    static @Nullable String safeIp() {
        String ip = safeHeader("X-Forwarded-For");
        return ObjectUtil.isNotNull(ip) ? ip : safeHeader("RemoteAddr");
    }
}
