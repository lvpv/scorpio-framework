package com.lvpb.scorpio.framework.auth.filter;

import cn.dev33.satoken.apikey.model.ApiKeyModel;
import cn.dev33.satoken.apikey.template.SaApiKeyUtil;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.auth.session.SessionKeys;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyTokens;
import com.lvpb.scorpio.framework.core.context.ActorType;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentity;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentityContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.NonNull;

/**
 * 已认证请求写入 {@link UserContext} / {@link TenantContext} / {@link ExecutionIdentityContext}。
 *
 * <p>优先会话登录；否则尝试有效 ApiKey（机器身份）。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
public class ExecuteIdentityFilter implements Filter {

    /**
     * 处理当前请求，并继续过滤链。
     *
     * {@inheritDoc}
     *
     * @param request 请求
     * @param response 响应
     * @param chain 过滤链
     */
    @Override
    public void doFilter(
            @NonNull ServletRequest request,
            @NonNull ServletResponse response,
            @NonNull FilterChain chain) throws IOException, ServletException {
        try {
            if (StpUtil.isLogin()) {
                writeSessionIdentity();
            } else {
                tryWriteApiKeyIdentity();
            }
            chain.doFilter(request, response);
        } finally {
            ExecutionIdentityContext.clear();
            TenantContext.clear();
            UserContext.clear();
        }
    }

    private void writeSessionIdentity() {
        Long userId = LoginIds.parseUserId(StpUtil.getLoginId());
        if (Objects.isNull(userId)) {
            return;
        }
        writeContexts(ActorType.USER, userId, readSessionLong(SessionKeys.TENANT_ID),
                readSessionString(SessionKeys.USERNAME));
    }

    private void tryWriteApiKeyIdentity() {
        try {
            String token = StpUtil.getTokenValueNotCut();
            if (!ApiKeyTokens.looksLikeApiKey(token)) {
                return;
            }
            SaApiKeyUtil.checkApiKey(token);
            ApiKeyModel model = SaApiKeyUtil.getApiKey(token);
            if (Objects.isNull(model)) {
                return;
            }
            Long userId = LoginIds.parseUserId(model.getLoginId());
            if (Objects.isNull(userId)) {
                return;
            }
            Object actorExtra = Objects.isNull(model.getExtraData())
                    ? null
                    : model.getExtraData().get(AuthConstant.ACTOR_TYPE_KEY);
            ActorType actorType = ActorType.SERVICE.getType().equals(String.valueOf(actorExtra))
                    ? ActorType.SERVICE
                    : ActorType.USER;
            writeContexts(actorType, userId, null, null);
        } catch (Exception ignored) {
            // 非 ApiKey 请求或未引入插件数据——忽略
        }
    }

    private void writeContexts(ActorType actorType, Long userId, Long tenantId, String username) {
        ExecutionIdentity.ExecutionIdentityBuilder identity = ExecutionIdentity.builder().actorType(actorType);
        if (actorType == ActorType.SERVICE) {
            identity.serviceUserId(userId);
        } else {
            identity.actorUserId(userId);
        }
        ExecutionIdentityContext.set(identity.build());
        if (Objects.nonNull(tenantId)) {
            TenantContext.setTenantId(tenantId);
        }
        UserContext.set(UserInfo.builder()
                .userId(userId)
                .tenantId(tenantId)
                .username(username)
                .build());
    }

    private Long readSessionLong(String key) {
        try {
            Object value = StpUtil.getTokenSession().get(key);
            if (Objects.isNull(value)) {
                return null;
            }
            if (value instanceof Number number) {
                return number.longValue();
            }
            return Long.valueOf(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }

    private String readSessionString(String key) {
        try {
            Object value = StpUtil.getTokenSession().get(key);
            return Objects.isNull(value) ? null : String.valueOf(value);
        } catch (Exception e) {
            return null;
        }
    }
}
