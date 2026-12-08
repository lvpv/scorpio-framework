package com.lvpb.scorpio.framework.auth.satoken;

import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.strategy.SaStrategy;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.spi.satoken.AuthConfig;
import com.lvpb.scorpio.framework.auth.spi.satoken.AuthConfigProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Sa-Token 可运营设置管理器（对齐官方配置模型）。
 *
 * <ul>
 *   <li>静态基线：由 {@code @Bean @Primary SaTokenConfig} 提供（官方方式 2）</li>
 *   <li>DB 动态：{@link SaStrategy#setGetSaTokenConfig} 返回本管理器持有的配置实例
 *       （官方 DB 动态方案）；策略内不调用 {@code SaManager.getConfig()}</li>
 *   <li>热刷只改动态项；tokenName/prefix 仅落库，标 restartRequired</li>
 * </ul>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@Slf4j
@RequiredArgsConstructor
public class SaTokenSettingsManager {

    /** 重启生效字段 */
    public static final String FIELD_TOKEN_NAME = "tokenName";

    /** 重启生效字段 */
    public static final String FIELD_TOKEN_PREFIX = "tokenPrefix";

    /** 框架基线：请求头名 */
    public static final String BASELINE_TOKEN_NAME = "Authorization";

    /** 框架基线：前缀 */
    public static final String BASELINE_TOKEN_PREFIX = "Bearer";

    /** SPI（可空） */
    private final ObjectProvider<AuthConfigProvider> provider;

    /** 当前生效配置（与 @Primary Bean 同一实例；SaStrategy 始终返回它） */
    private final SaTokenConfig active;

    /**
     * @param field 字段名
     * @return 生效分级；未知 null
     */
    public static @Nullable SaTokenSettingKind kindOf(String field) {
        return switch (field) {
            case FIELD_TOKEN_NAME, FIELD_TOKEN_PREFIX -> SaTokenSettingKind.RESTART;
            case "concurrent", "share", "maxLoginCount" -> SaTokenSettingKind.DYNAMIC_GLOBAL;
            case "timeoutSeconds", "activeTimeoutSeconds" -> SaTokenSettingKind.DYNAMIC_LOGIN;
            default -> null;
        };
    }

    /**
     * 构建框架基线 {@link SaTokenConfig}（供 {@code @Bean @Primary} 使用）。
     *
     * @return 基线配置
     */
    public static SaTokenConfig createBaselineConfig() {
        SaTokenConfig config = new SaTokenConfig();
        config.setTokenName(BASELINE_TOKEN_NAME);
        config.setTokenPrefix(BASELINE_TOKEN_PREFIX);
        config.setIsReadHeader(true);
        config.setIsReadCookie(false);
        config.setIsReadBody(false);
        config.setTimeout(30 * 24 * 60 * 60L);
        config.setActiveTimeout(-1);
        config.setDynamicActiveTimeout(true);
        // 双 Token：access 绝对寿命，禁止访问接口时滑动续期
        config.setAutoRenew(false);
        config.setIsConcurrent(false);
        config.setIsShare(true);
        config.setTokenStyle("uuid");
        config.setIsLog(false);
        return config;
    }

    /**
     * 启动安装：SPI bootstrap + 注册官方 {@code getSaTokenConfig} 策略。
     */
    public void install() {
        applyBootstrap(loadOrNull());
        // 官方 DB 动态：每次 getConfig() 走策略；禁止策略内再调 SaManager.getConfig()
        SaStrategy.instance.setGetSaTokenConfig(() -> active);
        log.info("[scorpio][auth] SaStrategy.getSaTokenConfig 已安装（SPI={}）",
                ObjectUtil.isNotNull(provider.getIfAvailable()));
    }

    /**
     * 热刷新（仅动态项）。
     *
     * @return 结果
     */
    public SaTokenSettingsApplyResult refresh() {
        AuthConfig loaded = loadOrNull();
        applyDynamic(loaded);
        List<String> pending = pendingRestartFields(loaded);
        log.info("[scorpio][auth] Sa-Token 设置已热刷新（仅动态项） restartRequired={}",
                !pending.isEmpty());
        return new SaTokenSettingsApplyResult(current(), !pending.isEmpty(), pending);
    }

    /**
     * 对照期望快照应用动态项并报告重启待对齐。
     *
     * @param desired 已落库期望
     * @return 结果
     */
    public SaTokenSettingsApplyResult applyDynamicAndReport(@Nullable AuthConfig desired) {
        applyDynamic(desired);
        List<String> pending = pendingRestartFields(desired);
        return new SaTokenSettingsApplyResult(current(), !pending.isEmpty(), pending);
    }

    /**
     * @return 当前状态（不改内存）
     */
    public SaTokenSettingsApplyResult status() {
        AuthConfig loaded = loadOrNull();
        List<String> pending = pendingRestartFields(loaded);
        return new SaTokenSettingsApplyResult(current(), !pending.isEmpty(), pending);
    }

    /**
     * @param settings 快照
     */
    public void applyBootstrap(@Nullable AuthConfig settings) {
        if (ObjectUtil.isNull(settings)) {
            logApplied("baseline-only");
            return;
        }
        applyRestartFields(active, settings);
        applyDynamicFields(active, settings);
        logApplied("bootstrap");
    }

    /**
     * @param settings 快照
     */
    public void applyDynamic(@Nullable AuthConfig settings) {
        if (ObjectUtil.isNull(settings)) {
            return;
        }
        applyDynamicFields(active, settings);
        logApplied("dynamic");
    }

    /**
     * @return 当前生效快照
     */
    public AuthConfig current() {
        return new AuthConfig(
                active.getTokenName(),
                StrUtil.nullToEmpty(active.getTokenPrefix()),
                active.getTimeout(),
                active.getActiveTimeout(),
                active.getIsConcurrent(),
                active.getIsShare(),
                active.getMaxLoginCount());
    }

    private @Nullable AuthConfig loadOrNull() {
        AuthConfigProvider spi = provider.getIfAvailable();
        if (ObjectUtil.isNull(spi)) {
            return null;
        }
        return spi.load();
    }

    private static void applyRestartFields(SaTokenConfig config, AuthConfig settings) {
        if (StrUtil.isNotBlank(settings.tokenName())) {
            config.setTokenName(settings.tokenName().trim());
        }
        if (ObjectUtil.isNotNull(settings.tokenPrefix())) {
            config.setTokenPrefix(settings.tokenPrefix().trim());
        }
    }

    private static void applyDynamicFields(SaTokenConfig config, AuthConfig settings) {
        if (ObjectUtil.isNotNull(settings.timeoutSeconds())) {
            config.setTimeout(settings.timeoutSeconds());
        }
        if (ObjectUtil.isNotNull(settings.activeTimeoutSeconds())) {
            config.setActiveTimeout(settings.activeTimeoutSeconds());
        }
        if (ObjectUtil.isNotNull(settings.concurrent())) {
            config.setIsConcurrent(settings.concurrent());
        }
        if (ObjectUtil.isNotNull(settings.share())) {
            config.setIsShare(settings.share());
        }
        if (ObjectUtil.isNotNull(settings.maxLoginCount())) {
            config.setMaxLoginCount(settings.maxLoginCount());
        }
    }

    private List<String> pendingRestartFields(@Nullable AuthConfig desired) {
        List<String> pending = new ArrayList<>(2);
        if (ObjectUtil.isNull(desired)) {
            return pending;
        }
        AuthConfig live = current();
        if (StrUtil.isNotBlank(desired.tokenName())
                && !Objects.equals(trimToNull(desired.tokenName()), trimToNull(live.tokenName()))) {
            pending.add(FIELD_TOKEN_NAME);
        }
        if (ObjectUtil.isNotNull(desired.tokenPrefix())
                && !Objects.equals(StrUtil.nullToEmpty(desired.tokenPrefix()).trim(),
                StrUtil.nullToEmpty(live.tokenPrefix()).trim())) {
            pending.add(FIELD_TOKEN_PREFIX);
        }
        return pending;
    }

    private static @Nullable String trimToNull(@Nullable String value) {
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        return value.trim();
    }

    private void logApplied(String phase) {
        log.info("[scorpio][auth] Sa-Token 设置已应用({})→SaTokenConfig: tokenName={}, prefix={}, "
                        + "timeout={}, activeTimeout={}, concurrent={}, share={}, maxLoginCount={}, "
                        + "dynamicActiveTimeout={}",
                phase,
                active.getTokenName(),
                active.getTokenPrefix(),
                active.getTimeout(),
                active.getActiveTimeout(),
                active.getIsConcurrent(),
                active.getIsShare(),
                active.getMaxLoginCount(),
                active.getDynamicActiveTimeout());
    }
}
