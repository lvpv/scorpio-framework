package com.lvpb.scorpio.framework.sso.core;

import cn.dev33.satoken.sso.message.SaSsoMessage;
import cn.dev33.satoken.sso.processor.SaSsoServerProcessor;
import cn.dev33.satoken.sso.template.SaSsoServerTemplate;
import com.lvpb.scorpio.framework.sso.constant.SsoMessageTypes;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * 业务自定义 SSO 消息构造与中心侧推送助手（样例类型见 {@link SsoMessageTypes}）。
 *
 * @author lvpb
 * @since 2026-12-12
 */
public final class SsoCustomMessages {

    private SsoCustomMessages() {
    }

    /**
     * 构造权限刷新消息。
     *
     * @param loginId 中心 loginId（通常 userId）
     * @return 待推送消息
     */
    @NonNull
    public static SaSsoMessage permRefresh(@NonNull Object loginId) {
        return new SaSsoMessage(SsoMessageTypes.PERM_REFRESH).set("loginId", loginId);
    }

    /**
     * 向全部可推送 Client 广播权限刷新（Server 角色）。
     *
     * @param loginId 中心 loginId
     * @param excludeClient 可空，排除某一 client
     */
    public static void pushPermRefreshToAll(@NonNull Object loginId, @Nullable String excludeClient) {
        SaSsoServerTemplate tpl = SaSsoServerProcessor.instance.ssoServerTemplate;
        SaSsoMessage message = permRefresh(loginId);
        if (!StringUtils.hasText(excludeClient)) {
            tpl.pushToAllClient(message);
        } else {
            tpl.pushToAllClient(message, excludeClient.trim());
        }
    }
}
