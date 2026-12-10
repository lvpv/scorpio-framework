package com.lvpb.scorpio.framework.social.service;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.util.SaFoxUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.auth.session.SessionLoginRequest;
import com.lvpb.scorpio.framework.auth.session.SessionToken;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import com.lvpb.scorpio.framework.social.exception.SocialReason;
import com.lvpb.scorpio.framework.social.model.SocialAuthorizeTicket;
import com.lvpb.scorpio.framework.social.model.SocialBoundUser;
import com.lvpb.scorpio.framework.social.model.SocialCallbackResult;
import com.lvpb.scorpio.framework.social.model.SocialLoginOptions;
import com.lvpb.scorpio.framework.social.model.SocialPlatformConfig;
import com.lvpb.scorpio.framework.social.model.SocialProfile;
import com.lvpb.scorpio.framework.social.spi.SocialAccountStore;
import com.lvpb.scorpio.framework.social.spi.SocialClient;
import com.lvpb.scorpio.framework.social.spi.SocialPlatformConfigSource;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;

/**
 * 社交登录编排：授权跳转、换码、绑定解析、纯 auth 建会话。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class SocialLoginService {

    private static final String GRANT_SOCIAL = "social";

    private final @NonNull SocialClientRegistry clientRegistry;
    private final @NonNull List<SocialPlatformConfigSource> configSources;
    private final @NonNull SocialAccountStore accountStore;
    private final @NonNull AuthSession authSession;

    /**
     * @param clientRegistry 连接器注册表
     * @param configSources  配置源（可多个；按 {@link SocialPlatformConfigSource#getOrder()} 升序，先命中完整配置先用）
     * @param accountStore   绑定存储
     * @param authSession    会话能力
     */
    public SocialLoginService(
            @NonNull SocialClientRegistry clientRegistry,
            @NonNull List<SocialPlatformConfigSource> configSources,
            @NonNull SocialAccountStore accountStore,
            @NonNull AuthSession authSession) {
        this.clientRegistry = clientRegistry;
        List<SocialPlatformConfigSource> sorted = new ArrayList<>(configSources);
        AnnotationAwareOrderComparator.sort(sorted);
        this.configSources = List.copyOf(sorted);
        this.accountStore = accountStore;
        this.authSession = authSession;
    }

    /**
     * 已注册平台（供前端下拉）。
     *
     * @return 平台列表
     */
    public @NonNull List<SocialPlatform> platforms() {
        return List.copyOf(clientRegistry.platforms());
    }

    /**
     * 已注册平台编码列表。
     *
     * @return 编码列表
     */
    public @NonNull List<String> platformCodes() {
        return platforms().stream().map(SocialPlatform::code).toList();
    }

    /**
     * 构造授权跳转票据（写入 state 缓存）。
     *
     * @param platform 平台编码或枚举名
     * @return 授权票据
     */
    public @NonNull SocialAuthorizeTicket authorize(@NonNull String platform) {
        return authorize(SocialPlatform.fromCode(platform));
    }

    /**
     * 构造授权跳转票据。
     *
     * @param platform 平台
     * @return 授权票据
     */
    public @NonNull SocialAuthorizeTicket authorize(@NonNull SocialPlatform platform) {
        SocialPlatformConfig config = requireConfig(platform);
        SocialClient client = clientRegistry.require(platform);
        String state = SaFoxUtil.getRandomString(32);
        SaManager.getSaTokenDao().set(
                SocialConstants.STATE_KEY_PREFIX + state,
                platform.code(),
                SocialConstants.STATE_TTL_SECONDS);
        String url = client.buildAuthorizeUrl(config, state);
        return new SocialAuthorizeTicket(platform, url, state);
    }

    /**
     * 校验 state 后换码，并尝试解析绑定。
     *
     * @param platform 平台编码
     * @param code     授权码
     * @param state    CSRF state
     * @return 回调结果
     */
    public @NonNull SocialCallbackResult complete(
            @NonNull String platform, @NonNull String code, @Nullable String state) {
        return complete(SocialPlatform.fromCode(platform), code, state);
    }

    /**
     * 校验 state 后换码，并尝试解析绑定。
     *
     * @param platform 平台
     * @param code     授权码
     * @param state    CSRF state
     * @return 回调结果
     */
    public @NonNull SocialCallbackResult complete(
            @NonNull SocialPlatform platform, @NonNull String code, @Nullable String state) {
        consumeState(platform, state);
        SocialProfile profile = exchange(platform, code);
        SocialBoundUser bound = accountStore.findBound(profile.platform(), profile.openId());
        return new SocialCallbackResult(profile, bound);
    }

    /**
     * 仅换码（业务已自行校验 state 时可用）。
     *
     * @param platform 平台编码
     * @param code     授权码
     * @return 档案
     */
    public @NonNull SocialProfile exchange(@NonNull String platform, @NonNull String code) {
        return exchange(SocialPlatform.fromCode(platform), code);
    }

    /**
     * 仅换码。
     *
     * @param platform 平台
     * @param code     授权码
     * @return 档案
     */
    public @NonNull SocialProfile exchange(@NonNull SocialPlatform platform, @NonNull String code) {
        SocialPlatformConfig config = requireConfig(platform);
        return clientRegistry.require(platform).exchangeCode(config, code);
    }

    /**
     * 要求已绑定；供 oauth {@code grant_type=social} / 后续 SSO 复用。
     *
     * @param platform 平台编码
     * @param openId   平台用户 ID
     * @return 绑定用户
     */
    public @NonNull SocialBoundUser requireBound(@NonNull String platform, @NonNull String openId) {
        return requireBound(SocialPlatform.fromCode(platform), openId);
    }

    /**
     * 要求已绑定。
     *
     * @param platform 平台
     * @param openId   平台用户 ID
     * @return 绑定用户
     */
    public @NonNull SocialBoundUser requireBound(@NonNull SocialPlatform platform, @NonNull String openId) {
        if (StrUtil.isBlank(openId)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "openId 不能为空");
        }
        SocialBoundUser bound = accountStore.findBound(platform, openId.trim());
        if (ObjectUtil.isNull(bound)) {
            throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "社交账号未绑定用户");
        }
        return bound;
    }

    /**
     * 绑定社交档案到本系统用户。
     *
     * @param userId  用户 ID
     * @param profile 档案
     * @return 绑定视图
     */
    public @NonNull SocialBoundUser bind(@NonNull Long userId, @NonNull SocialProfile profile) {
        return accountStore.bind(userId, profile);
    }

    /**
     * 解除当前用户的社交绑定（校验归属）。
     *
     * @param userId   本系统用户 ID
     * @param platform 平台编码
     * @param openId   平台用户 ID
     */
    public void unbind(@NonNull Long userId, @NonNull String platform, @NonNull String openId) {
        unbind(userId, SocialPlatform.fromCode(platform), openId);
    }

    /**
     * 解除当前用户的社交绑定（校验归属）。
     *
     * @param userId   本系统用户 ID
     * @param platform 平台
     * @param openId   平台用户 ID
     */
    public void unbind(@NonNull Long userId, @NonNull SocialPlatform platform, @NonNull String openId) {
        if (ObjectUtil.isNull(userId) || StrUtil.isBlank(openId)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "userId/openId 不能为空");
        }
        String trimmed = openId.trim();
        SocialBoundUser bound = accountStore.findBound(platform, trimmed);
        if (ObjectUtil.isNull(bound) || !userId.equals(bound.userId())) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "未找到可解绑的社交账号");
        }
        accountStore.unbind(userId, platform, trimmed);
    }

    /**
     * 纯 auth：授权码换档 → 已绑定则建 Sa 会话。
     *
     * @param platform 平台编码
     * @param code     授权码
     * @param state    state
     * @param options  会话选项（可空）
     * @return 会话 token
     */
    public @NonNull SessionToken loginByCode(
            @NonNull String platform,
            @NonNull String code,
            @Nullable String state,
            @Nullable SocialLoginOptions options) {
        SocialCallbackResult result = complete(platform, code, state);
        if (!result.bound() || ObjectUtil.isNull(result.boundUser())) {
            throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "社交账号未绑定用户");
        }
        return loginBound(result.boundUser(), options);
    }

    /**
     * 纯 auth：已知 platform+openId（已绑定）直接建会话。
     *
     * @param platform 平台编码
     * @param openId   平台用户 ID
     * @param options  会话选项
     * @return 会话 token
     */
    public @NonNull SessionToken loginByOpenId(
            @NonNull String platform, @NonNull String openId, @Nullable SocialLoginOptions options) {
        return loginBound(requireBound(platform, openId), options);
    }

    private @NonNull SessionToken loginBound(
            @NonNull SocialBoundUser bound, @Nullable SocialLoginOptions options) {
        SocialLoginOptions opts = ObjectUtil.defaultIfNull(options, SocialLoginOptions.empty());
        return authSession.login(new SessionLoginRequest(
                bound.userId(),
                opts.tenantId(),
                opts.clientId(),
                ObjectUtil.defaultIfNull(opts.device(), ClientType.ADMIN_WEB),
                null,
                null,
                bound.username(),
                GRANT_SOCIAL,
                null,
                null,
                null,
                opts.timeoutSeconds(),
                null,
                null));
    }

    private void consumeState(@NonNull SocialPlatform expected, @Nullable String state) {
        if (StrUtil.isBlank(state)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "缺少 state");
        }
        String key = SocialConstants.STATE_KEY_PREFIX + state.trim();
        String cached = SaManager.getSaTokenDao().get(key);
        SaManager.getSaTokenDao().delete(key);
        if (StrUtil.isBlank(cached) || !StrUtil.equals(expected.code(), cached)) {
            throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "无效或过期的 state");
        }
    }

    private @NonNull SocialPlatformConfig requireConfig(@NonNull SocialPlatform platform) {
        for (SocialPlatformConfigSource source : configSources) {
            SocialPlatformConfig config = source.getConfig(platform);
            if (ObjectUtil.isNotNull(config)
                    && StrUtil.isNotBlank(config.clientId())
                    && StrUtil.isNotBlank(config.clientSecret())
                    && StrUtil.isNotBlank(config.redirectUri())) {
                return config;
            }
        }
        throw new FrameworkException(SocialReason.SOCIAL_PLATFORM_CONFIG_REQUIRED);
    }
}
