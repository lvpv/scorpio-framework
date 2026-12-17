package com.lvpb.scorpio.framework.sso.sample;

import cn.dev33.satoken.sso.message.SaSsoMessage;
import cn.dev33.satoken.sso.template.SaSsoTemplate;
import cn.dev33.satoken.util.SaResult;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import com.lvpb.scorpio.framework.sso.constant.SsoMessageTypes;
import com.lvpb.scorpio.framework.sso.spi.SsoMessageHandler;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;

/**
 * 业务消息样例：{@code permRefresh}——Client 收到后按 loginId 刷新本端权限缓存。
 *
 * <p>中心推送示例：</p>
 * <pre>{@code
 * SaSsoMessage msg = new SaSsoMessage(SsoMessageTypes.PERM_REFRESH).set("loginId", userId);
 * SaSsoServerProcessor.instance.ssoServerTemplate.pushToAllClient(msg);
 * }</pre>
 *
 * @author lvpb
 * @since 2026-12-12
 */
@Slf4j
@RequiredArgsConstructor
public class PermRefreshSsoMessageHandler implements SsoMessageHandler {

    private final ObjectProvider<AuthSession> authSessionProvider;

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    @NonNull
    public String type() {
        return SsoMessageTypes.PERM_REFRESH;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @return 是否成立
     */
    @Override
    public boolean serverSide() {
        return false;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @return 是否成立
     */
    @Override
    public boolean clientSide() {
        return true;
    }

    /**
     * 处理这一次调用。
     *
     * {@inheritDoc}
     *
     * @param ssoTemplate 单点登录模板
     * @param message 消息
     * @return 结果
     */
    @Override
    @Nullable
    public Object handle(@NonNull SaSsoTemplate ssoTemplate, @NonNull SaSsoMessage message) {
        Object rawLoginId = message.get("loginId");
        if (Objects.isNull((rawLoginId)) || (!StringUtils.hasText((String.valueOf(rawLoginId))))) {
            return SaResult.error("permRefresh 缺少 loginId");
        }
        Long userId = LoginIds.parseUserId(rawLoginId);
        if (Objects.isNull((userId))) {
            return SaResult.error("permRefresh loginId 非法: " + rawLoginId);
        }
        AuthSession authSession = authSessionProvider.getIfAvailable();
        if (Objects.isNull((authSession))) {
            log.warn("{} permRefresh 跳过：无 AuthSession, userId={}", SsoConstants.LOG_PREFIX, userId);
            return SaResult.error("AuthSession unavailable");
        }
        authSession.invalidatePermissionCache(userId);
        authSession.refreshPermissions(userId);
        log.info("{} permRefresh 已刷新本端权限: userId={}", SsoConstants.LOG_PREFIX, userId);
        return SaResult.ok();
    }
}
