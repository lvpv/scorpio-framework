package com.lvpb.scorpio.framework.auth.session;

import java.util.Objects;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.SaTokenInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.event.AuthDomainEventPublisher;
import com.lvpb.scorpio.framework.auth.event.AuthLoginFailureEvent;
import com.lvpb.scorpio.framework.auth.satoken.StpInterfaceImpl;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.core.context.RequestContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.event.EventBus;
import java.util.HashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.util.StringUtils;

/**
 * 会话能力（非登录编排门面）：login/logout、踢人/顶人/切租户/封禁/在线查询/二级认证。
 *
 * <p>{@code loginId = userId}；当前租户写在 TokenSession。
 * 业务验密后再调 {@link #login}；禁止直接 {@code StpUtil.login}，以免跳过 Session 预载。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
@RequiredArgsConstructor
public class AuthSession {

    private final @NonNull AuthProvider authProvider;
    private final @NonNull ScorpioAuthProperties properties;
    /** {@code scorpio.tenant.multi-tenant=true} 时 SessionToken 才带 tenantId */
    private final boolean tenantSemanticEnabled;
    private final @NonNull ObjectProvider<EventBus> eventBusProvider;
    private final @NonNull ApplicationEventPublisher applicationEventPublisher;

    /**
     * 登录建会话（便捷：仅 userId；ip/UA 取 {@link RequestContext}）。
     *
     * @param userId 用户标识
     * @return 结果
     */
    public SessionToken login(@NonNull Long userId) {
        return login(SessionLoginRequest.of(userId));
    }

    /**
     * 登录建会话（便捷：userId + 租户 + 登录名；ip/UA 取 {@link RequestContext}）。
     *
     * @param userId 用户标识
     * @param tenantId 租户标识
     * @param username 用户名
     * @return 结果
     */
    public SessionToken login(@NonNull Long userId, @Nullable Long tenantId, @Nullable String username) {
        return login(SessionLoginRequest.of(userId, tenantId, username));
    }

    /**
     * 登录建会话（完整参数；ip/UA 空则回落 {@link RequestContext}）。
     *
     * @param request 请求
     * @return 结果
     */
    public SessionToken login(@NonNull SessionLoginRequest request) {
        Long preTenantId = Objects.requireNonNullElse(
                request.tenantId(),
                Objects.requireNonNullElse(TenantContext.getTenantId(), TenantContext.PLATFORM_TENANT_ID));
        Long originTenantId = TenantContext.getTenantId();
        TenantContext.setTenantId(preTenantId);
        try {
            return doLogin(request, preTenantId);
        } finally {
            TenantContext.setTenantId(originTenantId);
        }
    }

    private SessionToken doLogin(@NonNull SessionLoginRequest request, Long sessionTenantId) {
        Long userId = request.userId();

        ClientType deviceType = Objects.requireNonNullElse(request.device(), ClientType.ADMIN_WEB);
        // 有 clientId：Sa-Token deviceType 用客户端隔离；无则回落端类型名
        String device = (StringUtils.hasText(request.clientId()))
                ? request.clientId().trim()
                : deviceType.name();

        String ip = firstNonBlank(request.ip(), RequestContext.getClientIp());
        String userAgent = firstNonBlank(request.userAgent(), RequestContext.getUserAgent());

        SaLoginParameter param = new SaLoginParameter()
                .setDeviceType(device)
                .setExtra(LoginExtraKeys.IP, (Objects.isNull(ip) || (ip).isEmpty() ? null : (ip)))
                .setExtra(LoginExtraKeys.USER_AGENT, (Objects.isNull(userAgent) || (userAgent).isEmpty() ? null : (userAgent)))
                .setExtra(LoginExtraKeys.GRANT_TYPE, (Objects.isNull((request.grantType())) || (request.grantType()).isEmpty() ? null : (request.grantType())))
                .setExtra(LoginExtraKeys.USERNAME, (Objects.isNull((request.username())) || (request.username()).isEmpty() ? null : (request.username())))
                .setExtra(LoginExtraKeys.TENANT_ID, sessionTenantId)
                .setExtra(LoginExtraKeys.DEVICE, deviceType.name());
        if ((StringUtils.hasText(request.clientId()))) {
            param.setExtra(LoginExtraKeys.CLIENT_ID, request.clientId().trim());
        }
        if ((StringUtils.hasText(request.deviceId()))) {
            param.setDeviceId(request.deviceId().trim());
        }

        // 超时矩阵按端类型档；有 clientId 时 deviceType 已是 clientId，不能拿它查矩阵
        ScorpioAuthProperties.DeviceTimeout deviceTimeout = properties.getTimeout().get(deviceType.name());
        boolean sessionPinned = false;
        boolean activePinned = false;
        // OAuth 第一方：显式 timeoutSeconds（客户端 access）优先于设备/全局兜底
        if (Objects.nonNull((request.timeoutSeconds())) && request.timeoutSeconds() != 0L) {
            param.setTimeout(request.timeoutSeconds());
            sessionPinned = true;
        }
        if (Objects.nonNull(deviceTimeout)) {
            if (!sessionPinned && deviceTimeout.getSession() > 0) {
                param.setTimeout(deviceTimeout.getSession());
                sessionPinned = true;
            }
            if (deviceTimeout.getActive() > 0) {
                param.setActiveTimeout(deviceTimeout.getActive());
                activePinned = true;
            }
        }
        var satoken = SaManager.getConfig();
        if (!sessionPinned) {
            param.setTimeout(satoken.getTimeout());
        }
        if (!activePinned) {
            param.setActiveTimeout(satoken.getActiveTimeout());
        }
        if (Objects.nonNull((request.concurrent()))) {
            param.setIsConcurrent(request.concurrent());
        }
        if (Objects.nonNull((request.share()))) {
            param.setIsShare(request.share());
        }
        if (Objects.nonNull((request.maxLoginCount()))) {
            param.setMaxLoginCount(request.maxLoginCount());
        }

        StpUtil.checkDisable(userId);
        StpUtil.login(userId, param);
        preloadSession(
                userId,
                sessionTenantId,
                request.username(),
                request.clientId(),
                deviceType.name(),
                request.grantType());
        writeLoginAuditAttrs(ip, request.grantType());

        Long protocolTenantId = tenantSemanticEnabled
                ? Objects.requireNonNullElse(request.tenantId(), TenantContext.getTenantId())
                : null;
        return buildSessionToken(userId, protocolTenantId, request.payload(), param.getTimeout());
    }

    /** 注销当前会话。 */
    public void logout() {
        StpUtil.logout();
    }

    /**
     * 业务验密失败时发布登录失败事件（EventBus 优先，否则本地 Spring 事件）。
     *
     * @param userId 用户标识
     * @param tenantId 租户标识
     * @param username 用户名
     * @param grantType 授权类型
     * @param failureCode 失败编码
     * @param failureReason 失败原因
     */
    public void publishLoginFailure(
            @Nullable Long userId,
            @Nullable Long tenantId,
            @Nullable String username,
            @Nullable String grantType,
            @Nullable String failureCode,
            @Nullable String failureReason) {
        publishLoginFailure(userId, tenantId, username, grantType, null, null, failureCode, failureReason);
    }

    /** 登录失败事件（可带 clientId / 端类型）。 */
    public void publishLoginFailure(
            @Nullable Long userId,
            @Nullable Long tenantId,
            @Nullable String username,
            @Nullable String grantType,
            @Nullable String clientId,
            @Nullable String clientType,
            @Nullable String failureCode,
            @Nullable String failureReason) {
        String ip = firstNonBlank(null, RequestContext.getClientIp());
        String ua = firstNonBlank(null, RequestContext.getUserAgent());
        AuthDomainEventPublisher.publish(
                eventBusProvider,
                applicationEventPublisher,
                new AuthLoginFailureEvent(
                        userId,
                        tenantId,
                        grantType,
                        clientId,
                        clientType,
                        ip,
                        ua,
                        username,
                        failureCode,
                        failureReason));
    }

    /**
     * 按最新 {@link AuthProvider} 重载并写入 Account-Session 权限/角色缓存。
     *
     * @param userId 用户标识
     */
    public void refreshPermissions(@NonNull Long userId) {
        reloadPermissions(userId);
    }

    /**
     * 清掉 Session 内权限/角色缓存（下次鉴权回源 AuthProvider）。
     *
     * @param userId 用户标识
     */
    public void invalidatePermissionCache(@NonNull Long userId) {
        var saSession = StpUtil.getSessionByLoginId(userId, false);
        if (Objects.isNull(saSession)) {
            return;
        }
        saSession.delete(StpInterfaceImpl.SESSION_PERMISSION_KEY);
        saSession.delete(StpInterfaceImpl.SESSION_ROLE_KEY);
    }

    /** 踢下线（按 userId；可按端类型）。 */
    public void kickout(Long userId, @Nullable ClientType device) {
        if (Objects.isNull(device)) {
            StpUtil.kickout(userId);
        } else {
            StpUtil.kickout(userId, device.name());
        }
    }

    /** 踢下线（按 OAuth/业务 clientId，与登录时 deviceType 对齐）。 */
    public void kickoutByClientId(@NonNull Long userId, @Nullable String clientId) {
        if ((!StringUtils.hasText(clientId))) {
            StpUtil.kickout(userId);
        } else {
            StpUtil.kickout(userId, clientId.trim());
        }
    }

    /** 顶人下线（按 userId；可按端类型）。 */
    public void replaced(Long userId, @Nullable ClientType device) {
        if (Objects.isNull(device)) {
            StpUtil.replaced(userId);
        } else {
            StpUtil.replaced(userId, device.name());
        }
    }

    /** 顶人下线（按 clientId）。 */
    public void replacedByClientId(@NonNull Long userId, @Nullable String clientId) {
        if ((!StringUtils.hasText(clientId))) {
            StpUtil.replaced(userId);
        } else {
            StpUtil.replaced(userId, clientId.trim());
        }
    }

    /**
     * 切换租户：不换 token / 不重新 login；改写 TokenSession 并按新租户重载权限。
     *
     * @param newTenantId 新的租户标识
     * @return 结果
     */
    public SessionToken switchTenant(@NonNull Long newTenantId) {
        StpUtil.checkLogin();
        Long userId = StpUtil.getLoginIdAsLong();
        var tokenSession = StpUtil.getTokenSession();
        String username = readSessionString(SessionKeys.USERNAME);

        tokenSession.set(SessionKeys.TENANT_ID, newTenantId);
        tokenSession.set(SessionKeys.USER_ID, userId);

        Long originTenantId = TenantContext.getTenantId();
        TenantContext.setTenantId(newTenantId);
        try {
            reloadPermissions(userId);
        } finally {
            TenantContext.setTenantId(originTenantId);
        }

        if (Objects.nonNull(username)) {
            tokenSession.set(SessionKeys.USERNAME, username);
        }

        Long protocolTenantId = tenantSemanticEnabled ? newTenantId : null;
        return buildSessionToken(userId, protocolTenantId, null, StpUtil.getTokenTimeout());
    }

    // ---------- 在线 / 会话查询（官方 StpUtil 薄封装）----------

    /** 当前请求是否已登录。 */
    public boolean isLogin() {
        return StpUtil.isLogin();
    }

    /** 指定用户是否仍有有效会话。 */
    public boolean isLogin(@NonNull Long userId) {
        return StpUtil.isLogin(userId);
    }

    /** 当前 token 详情（未登录可能抛异常，调用方先 {@link #isLogin()}）。 */
    public SaTokenInfo currentTokenInfo() {
        return StpUtil.getTokenInfo();
    }

    /** 用户全部 token 值（在线会话列表）。 */
    public List<String> listTokenValues(@NonNull Long userId) {
        return StpUtil.getTokenValueListByLoginId(userId);
    }

    /** 用户指定设备类型的 token 列表。 */
    public List<String> listTokenValues(@NonNull Long userId, @Nullable ClientType device) {
        if (Objects.isNull(device)) {
            return listTokenValues(userId);
        }
        return StpUtil.getTokenValueListByLoginId(userId, device.name());
    }

    /** 用户指定客户端的 token 列表。 */
    public List<String> listTokenValuesByClientId(@NonNull Long userId, @Nullable String clientId) {
        if ((!StringUtils.hasText(clientId))) {
            return listTokenValues(userId);
        }
        return StpUtil.getTokenValueListByLoginId(userId, clientId.trim());
    }

    /**
     * 按关键字分页检索 token（官方 {@code searchTokenValue}）。
     *
     * @param keyword 关键字，空串=全部前缀
     * @param start   起始下标
     * @param size    条数
     * @param sort    是否排序
     *
     * @return 结果集合
     */
    public List<String> searchTokenValues(
            @Nullable String keyword, int start, int size, boolean sort) {
        return StpUtil.searchTokenValue((Objects.isNull(keyword) ? "" : (keyword)), start, size, sort);
    }

    // ---------- 封禁（官方 disable / untieDisable）----------

    /**
     * 封禁账号（秒；-1=永久）。
     *
     * @param userId 用户标识
     * @param disableSeconds 禁用秒数
     */
    public void disable(@NonNull Long userId, long disableSeconds) {
        StpUtil.disable(userId, disableSeconds);
    }

    /**
     * 封禁账号某服务维度。
     *
     * @param userId 用户标识
     * @param service 服务
     * @param disableSeconds 禁用秒数
     */
    public void disable(@NonNull Long userId, @NonNull String service, long disableSeconds) {
        StpUtil.disable(userId, service, disableSeconds);
    }

    /**
     * 解除临时禁用。
     *
     * @param userId 用户标识
     */
    public void untieDisable(@NonNull Long userId) {
        StpUtil.untieDisable(userId);
    }

    /**
     * 解除临时禁用。
     *
     * @param userId 用户标识
     * @param services 服务
     */
    public void untieDisable(@NonNull Long userId, @NonNull String... services) {
        StpUtil.untieDisable(userId, services);
    }

    /**
     * 该用户是否处于封禁。
     *
     * @param userId 用户标识
     * @return 是否成立
     */
    public boolean isDisable(@NonNull Long userId) {
        return StpUtil.isDisable(userId);
    }

    /** 剩余封禁秒；-2=未封禁；-1=永久。 */
    public long getDisableTime(@NonNull Long userId) {
        return StpUtil.getDisableTime(userId);
    }

    /**
     * 开启二级认证。
     *
     * @param safeTimeSeconds 安全时间秒数
     */
    public void openSafe(long safeTimeSeconds) {
        StpUtil.openSafe(safeTimeSeconds);
    }

    /**
     * 开启二级认证。
     *
     * @param service 服务
     * @param safeTimeSeconds 安全时间秒数
     */
    public void openSafe(@NonNull String service, long safeTimeSeconds) {
        StpUtil.openSafe(service, safeTimeSeconds);
    }

    /**
     * 检查二级认证是否有效。
     */
    public void checkSafe() {
        StpUtil.checkSafe();
    }

    /**
     * 检查二级认证是否有效。
     *
     * @param service 服务
     */
    public void checkSafe(@NonNull String service) {
        StpUtil.checkSafe(service);
    }

    /**
     * 当前会话的二级认证是否仍有效。
     *
     * @return 是否成立
     */
    public boolean isSafe() {
        return StpUtil.isSafe();
    }

    /**
     * 关闭二级认证。
     */
    public void closeSafe() {
        StpUtil.closeSafe();
    }

    /**
     * 关闭二级认证。
     *
     * @param service 服务
     */
    public void closeSafe(@NonNull String service) {
        StpUtil.closeSafe(service);
    }

    private void preloadSession(
            Long userId,
            Long tenantId,
            @Nullable String username,
            @Nullable String clientId,
            @Nullable String clientType,
            @Nullable String grantType) {
        var tokenSession = StpUtil.getTokenSession();
        tokenSession.set(SessionKeys.USER_ID, userId);
        tokenSession.set(SessionKeys.TENANT_ID, tenantId);
        if (Objects.nonNull(username)) {
            tokenSession.set(SessionKeys.USERNAME, username);
        }
        if ((StringUtils.hasText(clientId))) {
            tokenSession.set(SessionKeys.CLIENT_ID, clientId.trim());
        }
        if ((StringUtils.hasText(clientType))) {
            tokenSession.set(LoginExtraKeys.DEVICE, clientType.trim());
        }
        if ((StringUtils.hasText(grantType))) {
            tokenSession.set(LoginExtraKeys.GRANT_TYPE, grantType.trim());
        }
        reloadPermissions(userId);
    }

    /**
     * 写入在线用户展示用的登录 IP / 时间（epoch millis）。
     *
     * <p>真实登录覆盖写入；{@code refresh_token} 换票用 {@code setByNull}，便于 RT.extra 还原后保留首次值。</p>
     */
    private void writeLoginAuditAttrs(@Nullable String ip, @Nullable String grantType) {
        var tokenSession = StpUtil.getTokenSession();
        boolean refresh = java.util.Objects.equals(("refresh_token"), (grantType));
        long now = System.currentTimeMillis();
        if ((StringUtils.hasText(ip))) {
            if (refresh) {
                tokenSession.setByNull(SessionKeys.LOGIN_IP, ip.trim());
            } else {
                tokenSession.set(SessionKeys.LOGIN_IP, ip.trim());
            }
        }
        if (refresh) {
            tokenSession.setByNull(SessionKeys.LOGIN_TIME, now);
        } else {
            tokenSession.set(SessionKeys.LOGIN_TIME, now);
        }
    }

    private void reloadPermissions(Long userId) {
        if (properties.getPermissionSource() != ScorpioAuthProperties.PermissionSource.session) {
            return;
        }
        var saSession = StpUtil.getSessionByLoginId(userId);
        saSession.set(StpInterfaceImpl.SESSION_PERMISSION_KEY,
                new HashSet<>(authProvider.findPermissions(userId)));
        saSession.set(StpInterfaceImpl.SESSION_ROLE_KEY,
                new HashSet<>(authProvider.findRoles(userId)));
    }

    private SessionToken buildSessionToken(
            @NonNull Long userId,
            @Nullable Long tenantId,
            @Nullable Object payload,
            long expiresInSeconds) {
        var cfg = SaManager.getConfig();
        return new SessionToken(
                StpUtil.getTokenValue(),
                cfg.getTokenName(),
                (Objects.isNull((cfg.getTokenPrefix())) ? "" : (cfg.getTokenPrefix())),
                expiresInSeconds,
                userId,
                tenantId,
                payload);
    }

    @Nullable
    private static String readSessionString(String key) {
        try {
            Object value = StpUtil.getTokenSession().get(key);
            return Objects.isNull(value) ? null : String.valueOf(value);
        } catch (Exception e) {
            return null;
        }
    }

    /** 显式值优先，否则回落（都空则 null）。 */
    @Nullable
    private static String firstNonBlank(@Nullable String explicit, @Nullable String fallback) {
        if ((StringUtils.hasText(explicit))) {
            return explicit;
        }
        return (StringUtils.hasText(fallback)) ? fallback : null;
    }
}
