package com.lvpb.scorpio.framework.auth.facade;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.auth.exception.AuthReason;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import com.lvpb.scorpio.framework.auth.strategy.LoginStrategy;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.bridge.PermissionBridge;
import com.lvpb.scorpio.framework.auth.event.AuthLoginFailureEvent;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 登录门面（17 号规格 Q-A04③——AuthFacade：业务调用入口）
 *
 * <p>复合 loginId 内聚 + 策略注册表分发 + Session 预载 + 审计钩子一体：
 * 业务唯一登录 API——直调 StpUtil 破坏编码协议（三面分治的命令面强制）。</p>
 *
 * <p>Session 预载（Q-A04②）：
 * TokenSession 写 UserInfo（请求期零查库）+ SaSession 写权限聚合
 * （session 档鉴权零查库——双档 permission-source 在权限桥侧切换）。</p>
 *
 * @author lvpb
 */
public class AuthFacade {

    private final List<LoginStrategy> strategies;
    private final AuthProvider authProvider;
    private final ScorpioAuthProperties properties;
    /**
     * 登录结果增强器（可选——Spring 容器收集；无 Bean 空列表，payload 不写入）
     */
    private final List<LoginResultEnhancer> resultEnhancers;
    /**
     * 租户语义开关（协议层判定）：multiTenant=true 时 LoginResult 才携带 tenantId；
     * false（单租户兜底/无 tenant 模块）协议恒 null——内部会话/数据层仍恒有租户段，
     * 仅返回层面不含租户语义（2026-11-01 用户裁决：非租户应用返回纯净信息）
     */
    private final boolean tenantSemanticEnabled;
    /** 失败审计事件发布（登录日志订阅） */
    private final ApplicationEventPublisher eventPublisher;
    private final Map<String, LoginStrategy> strategyCache = new ConcurrentHashMap<>();

    /**
     * 构造注入（v1.2：增 enhancers——登录扩展载荷通道）。
     *
     * @param strategies            登录策略列表（Spring 容器收集）
     * @param authProvider          用户 SPI
     * @param properties            配置面
     * @param resultEnhancers       登录结果增强器（可空——Spring 空收集注入空列表）
     * @param tenantSemanticEnabled 租户语义开关（scorpio.tenant.multi-tenant——
     *                              装配层 Environment 读，auth 对 tenant 模块零类依赖）
     * @param eventPublisher        事件发布器（登录失败 → AuthLoginFailureEvent）
     */
    public AuthFacade(List<LoginStrategy> strategies, AuthProvider authProvider,
                      ScorpioAuthProperties properties,
                      java.util.@Nullable List<LoginResultEnhancer> resultEnhancers,
                      boolean tenantSemanticEnabled,
                      ApplicationEventPublisher eventPublisher) {
        this.strategies = strategies;
        this.authProvider = authProvider;
        this.properties = properties;
        this.resultEnhancers = ObjectUtil.defaultIfNull(resultEnhancers, java.util.List.of());
        this.tenantSemanticEnabled = tenantSemanticEnabled;
        this.eventPublisher = eventPublisher;
        strategies.forEach(s -> {
            LoginStrategy previous = strategyCache.putIfAbsent(s.getGrantType(), s);
            if (ObjectUtil.isNotNull(previous)) {
                throw new FrameworkException(AuthReason.DUPLICATE_GRANT_TYPE);
            }
        });
    }

    /**
     * 密码登录简化重载（无租户+默认设备）。
     *
     * @param username 登录名
     * @param password 密码
     * @return 登录结果
     */
    public LoginResult login(String username, String password) {
        return login(LoginCommand.password(username, password));
    }

    /**
     * 密码登录全量重载。
     *
     * @param username 登录名
     * @param password 密码
     * @param tenantId 租户 ID（null 平台兜底）
     * @param device   设备
     * @param ip       来源 IP
     * @param userAgent UA
     * @return 登录结果
     */
    public LoginResult login(String username, String password,
                             @Nullable Long tenantId, @Nullable ClientType device,
                             @Nullable String ip, @Nullable String userAgent) {
        return login(LoginCommand.password(username, password, tenantId, device, ip, userAgent));
    }

    /**
     * 仅校验通道（策略注册表分发 + 审计——不建会话，2026-11-01 统一收敛）。
     *
     * <p><b>消费方</b>：oauth 的 password/sms_code/social grant Handler——
     * 协议型授权（grant）语义为"凭据换 token 非会话登录"，不能调 {@link #login}
     * （会错误建立会话）；此前各 Handler 复刻校验逻辑（代码路径独立——策略修复
     * 漂移 + 审计缺失），本通道使协议授权与 NATIVE 登录<b>同一策略同一校验同一码值</b>。</p>
     *
     * <p><b>审计</b>：grant 不建会话 → 官方 listener 链天然不触发——本通道手动
     * 补齐（成功：AuthLoginSuccessEvent + SPI 钩子，与事件桥双通道对齐）。</p>
     *
     * @param command 登录命令（grantType 分发）
     * @return 认证通过的用户对象（调用方自行构造复合 id / 协议凭证）
     */
    public AuthUser authenticateOnly(@NonNull LoginCommand command) {
        LoginStrategy strategy = strategyCache.get(command.grantType());
        if (ObjectUtil.isNull(strategy)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        AuthUser user;
        try {
            user = strategy.authenticate(command);
        } catch (Exception ex) {
            // 失败审计钩子（2026-11-01 真实项目标准补齐：防爆破计数/失败日志
            // 经 SPI onLoginFailure——此前仅成功钩，失败无消费点导致锁定链断裂）
            publishLoginFailure(command, ex);
            throw ex;
        }
        // grant 成功审计（手动触发——非会话链无官方 listener）
        authProvider.onLoginSuccess(user.userId(), command.grantType(),
                StrUtil.emptyIfNull(command.ip()), StrUtil.emptyIfNull(command.userAgent()));
        return user;
    }

    /**
     * 全量登录入口（策略注册表分发 + 复合 id + Session 预载）。
     *
     * @param command 登录命令
     * @return 登录结果
     */
    public LoginResult login(@NonNull LoginCommand command) {
        LoginStrategy strategy = strategyCache.get(command.grantType());
        if (ObjectUtil.isNull(strategy)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        // ⓪ 租户上下文预置（2026-11-24 登录实测补——HTML 测试页首打 HTTP 登录链暴露）：
        // 策略期查库（authenticate → AuthProvider.findByXxx）发生在会话建立前，
        // TenantContext 尚空而 multi-tenant 行级改写器要求租户段——登录是无会话的
        // 特例请求，上下文由命令预置（取值链与 ② 会话权威链完全一致，认证后不再校正）。
        // finally 恢复原值（通常 null——请求线程归还池前不留登录残留）
        Long preTenantId = ObjectUtil.defaultIfNull(command.tenantId(),
                ObjectUtil.defaultIfNull(TenantContext.getTenantId(), TenantContext.PLATFORM_TENANT_ID));
        Long originTenantId = TenantContext.getTenantId();
        TenantContext.setTenantId(preTenantId);
        try {
            return doLogin(strategy, command, preTenantId);
        } finally {
            TenantContext.setTenantId(originTenantId);
        }
    }

    /**
     * 登录主流程（预置租户上下文内执行——login() ⓪ 段包揽 try/finally）。
     *
     * @param strategy       策略（已解析）
     * @param command        登录命令
     * @param preTenantId    预置租户（已写入 TenantContext——会话与协议取值同源）
     * @return 登录结果
     */
    private LoginResult doLogin(@NonNull LoginStrategy strategy, @NonNull LoginCommand command, Long preTenantId) {
        // ① 策略认证 → 用户对象（v1.2：AuthUser——策略期查得的用户信息不丢弃）
        AuthUser user;
        try {
            user = strategy.authenticate(command);
        } catch (Exception ex) {
            // 失败审计：SPI 钩子 + AuthLoginFailureEvent（登录日志订阅）
            publishLoginFailure(command, ex);
            throw ex;
        }
        Long userId = user.userId();
        // ② 复合 loginId 构造——内部会话租户取值链（内部恒双段）：
        // 命令显式租户 → TenantContext（TenantWebFilter 已解析的请求级租户）→ 平台租户 1 兜底
        // （⓪ 预置后 TenantContext 已是同一值——取值链各段殊途同归，保留链式语义）
        Long sessionTenantId = ObjectUtil.defaultIfNull(command.tenantId(),
                ObjectUtil.defaultIfNull(TenantContext.getTenantId(), TenantContext.PLATFORM_TENANT_ID));
        String compositeId = CompositeLoginId.build(sessionTenantId, userId);
        // ③ StpUtil.login + 审计载荷
        String device = ObjectUtil.isNotNull(command.device()) ? command.device().name() : ClientType.ADMIN_WEB.name();
        SaLoginParameter param = new SaLoginParameter()
                .setDeviceType(device)
                .setExtra("ip", StrUtil.emptyIfNull(command.ip()))
                .setExtra("userAgent", StrUtil.emptyIfNull(command.userAgent()))
                .setExtra("grantType", command.grantType())
                .setExtra("username", StrUtil.emptyIfNull(command.username()));
        // 超时：设备档 scorpio.auth.timeout.* 正值优先；否则取 SaStrategy 下发的
        // SaTokenConfig（SPI 可运营覆盖）经 SaLoginParameter 打进本会话。
        ScorpioAuthProperties.DeviceTimeout deviceTimeout =
                properties.getTimeout().get(device);
        boolean sessionPinned = false;
        boolean activePinned = false;
        if (ObjectUtil.isNotNull(deviceTimeout)) {
            if (deviceTimeout.getSession() > 0) {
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
        // 客户端级同端互斥（OAuth ClientConfig 覆盖全局 satoken.*）
        if (ObjectUtil.isNotNull(command.concurrent())) {
            param.setIsConcurrent(command.concurrent());
        }
        if (ObjectUtil.isNotNull(command.share())) {
            param.setIsShare(command.share());
        }
        if (ObjectUtil.isNotNull(command.maxLoginCount())) {
            param.setMaxLoginCount(command.maxLoginCount());
        }
        StpUtil.login(compositeId, param);
        // ④ Session 预载（TokenSession 身份 + SaSession 权限聚合）
        preloadSession(compositeId, userId, sessionTenantId, user.username());
        // 协议层 tenantId 条件化（v1.2 纯净化）：租户语义开（multiTenant=true——
        // 装配层判定）才返回解析值（命令显式 → TenantContext）；
        // 单租户兜底/无 tenant 模块协议恒 null——内部会话仍恒有租户段（数据层不变）
        Long protocolTenantId = tenantSemanticEnabled
                ? ObjectUtil.defaultIfNull(command.tenantId(), TenantContext.getTenantId())
                : null;
        // 业务扩展载荷（enhancer 回调——首个非 null 即写入；零 Bean 时 payload=null）
        Object payload = null;
        for (LoginResultEnhancer enhancer : resultEnhancers) {
            payload = enhancer.createPayload(user, command);
            if (ObjectUtil.isNotNull(payload)) {
                break;
            }
        }
        return new LoginResult(StpUtil.getTokenValue(), userId, protocolTenantId, payload);
    }

    /**
     * 注销（当前会话）。
     */
    public void logout() {
        StpUtil.logout();
    }

    /**
     * 踢下线（按租户×用户×设备精准打击）。
     *
     * @param tenantId 租户 ID
     * @param userId   用户 ID
     * @param device   设备（null=全设备）
     */
    public void kickout(Long tenantId, Long userId, @Nullable ClientType device) {
        String compositeId = CompositeLoginId.build(tenantId, userId);
        if (ObjectUtil.isNull(device)) {
            StpUtil.kickout(compositeId);
        } else {
            StpUtil.kickout(compositeId, device.name());
        }
    }

    /**
     * 切换租户（16 号 Q-T08——logout 旧域 + login 新域 = 重签 token）。
     *
     * @param newTenantId 新租户
     * @return 新登录结果
     */
    public LoginResult switchTenant(Long newTenantId) {
        String currentComposite = String.valueOf(StpUtil.getLoginId());
        Long userId = CompositeLoginId.parseUserId(currentComposite);
        StpUtil.logout();
        // 切租户免二次密码——直接构造复合 id 登录（16 号"更新登录态/重签"）
        String compositeId = CompositeLoginId.build(newTenantId, userId);
        String device = String.valueOf(StpUtil.getLoginDeviceType());
        StpUtil.login(compositeId, device);
        preloadSession(compositeId, userId, newTenantId, null);
        // 切租户是显式租户会话——协议层返回新租户；payload 无（切租户不重跑 enhancer——
        // 用户信息未变，业务如需刷新自行重取）
        return new LoginResult(StpUtil.getTokenValue(), userId, newTenantId, null);
    }

    /**
     * 续签（Q-A05⑥ NATIVE 免登——APP 定期静默调用延长会话）。
     *
     * @param device 设备
     */
    public void renew(ClientType device) {
        if (StpUtil.isLogin()) {
            StpUtil.renewTimeout(StpUtil.getTokenTimeout());
        }
    }

    /**
     * Session 预载（登录时一次——请求期零查库）。
     *
     * @param compositeId 复合 id
     * @param userId     用户 ID
     * @param tenantId   租户 ID
     */
    private void preloadSession(String compositeId, Long userId, Long tenantId,
                                @Nullable String username) {
        // TokenSession 写身份（请求期 Filter 反序列化→UserContext 零查库）
        // F37：username 同入 TokenSession——登录链 AuthUser 在手零查库；
        // 切租户路径无新认证传 null（会话键保持原值）
        var tokenSession = StpUtil.getTokenSession();
        tokenSession.set("userId", userId);
        tokenSession.set("tenantId", tenantId);
        if (ObjectUtil.isNotNull(username)) {
            tokenSession.set("username", username);
        }
        // SaSession 写权限聚合（session 档——鉴权零查库）
        if (properties.getPermissionSource() == ScorpioAuthProperties.PermissionSource.session) {
            var saSession = StpUtil.getSessionByLoginId(compositeId);
            saSession.set(PermissionBridge.SESSION_PERMISSION_KEY,
                    new java.util.HashSet<>(authProvider.findPermissions(userId)));
            saSession.set(PermissionBridge.SESSION_ROLE_KEY,
                    new java.util.HashSet<>(authProvider.findRoles(userId)));
        }
    }

    /**
     * 登录失败审计（SPI 钩子 + 领域事件；失败明细供登录日志落库）。
     */
    private void publishLoginFailure(LoginCommand command, Exception ex) {
        String ip = StrUtil.emptyIfNull(command.ip());
        String ua = StrUtil.emptyIfNull(command.userAgent());
        String username = StrUtil.emptyToNull(command.username());
        authProvider.onLoginFailure(username, command.grantType(), ip, ua);
        String code = null;
        String reason = StrUtil.emptyToNull(ex.getMessage());
        if (ex instanceof BusinessException business) {
            code = String.valueOf(business.getCode());
            if (StrUtil.isBlank(reason)) {
                reason = business.getMessage();
            }
        } else if (ex instanceof FrameworkException framework
                && ObjectUtil.isNotNull(framework.getReason())) {
            code = framework.getReason().reason();
        }
        eventPublisher.publishEvent(new AuthLoginFailureEvent(
                this,
                null,
                ObjectUtil.defaultIfNull(command.tenantId(), TenantContext.getTenantId()),
                command.grantType(),
                ip,
                ua,
                username,
                code,
                reason));
    }
}
