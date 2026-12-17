package com.lvpb.scorpio.framework.auth.satoken;

import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.strategy.SaStrategy;
import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.spi.satoken.AuthConfig;
import com.lvpb.scorpio.framework.auth.spi.satoken.AuthConfigProvider;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.util.StringUtils;

/**
 * Sa-Token 可运营设置管理器（官方唯一 Config 上的方式二合并 + DB SPI）。
 *
 * <ul>
 *   <li>静态：官方 {@code SaTokenConfig} Bean（{@code sa-token.*} 已绑定）+
 *       {@link SaTokenConfigCustomizer} 就地改</li>
 *   <li>DB：{@link SaStrategy#setGetSaTokenConfig} 返回同一实例；策略内不调
 *       {@code SaManager.getConfig()}</li>
 *   <li>热刷只改 SPI 动态 5 项；tokenName/prefix 仅 bootstrap；不重放 Customizer、
 *       不冲掉 oauth 覆盖的 {@code autoRenew}</li>
 * </ul>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@Slf4j
public class SaTokenSettingsManager {

    /** 重启生效字段 */
    public static final String FIELD_TOKEN_NAME = "tokenName";

    /** 重启生效字段 */
    public static final String FIELD_TOKEN_PREFIX = "tokenPrefix";

    /** 产品钉死：请求头名 */
    public static final String BASELINE_TOKEN_NAME = "Authorization";

    /** 产品钉死：前缀 */
    public static final String BASELINE_TOKEN_PREFIX = "Bearer";

    private final ObjectProvider<AuthConfigProvider> provider;

    private final ObjectProvider<SaTokenConfigCustomizer> customizers;

    private final ApplicationContext applicationContext;

    private final ScorpioAuthProperties authProperties;

    /** 官方唯一配置实例（yml 已绑；Customizer / SPI 就地改） */
    private final SaTokenConfig active;

    /**
     * 创建实例。
     *
     * @param provider 提供方
     * @param customizers 定制器
     * @param applicationContext 应用上下文
     * @param authProperties 认证配置
     * @param active 是否生效
     */
    public SaTokenSettingsManager(
            ObjectProvider<AuthConfigProvider> provider,
            ObjectProvider<SaTokenConfigCustomizer> customizers,
            ApplicationContext applicationContext,
            ScorpioAuthProperties authProperties,
            SaTokenConfig active) {
        this.provider = provider;
        this.customizers = customizers;
        this.applicationContext = applicationContext;
        this.authProperties = authProperties;
        this.active = active;
    }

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
     * 启动安装：断言单实例 → Customizer → 设备 active 兜底 → SPI bootstrap → 策略。
     */
    public void install() {
        assertSingleSaTokenConfig();
        runCustomizers();
        ensureDynamicActiveTimeoutForDeviceMatrix();
        applyBootstrap(loadOrNull());
        SaStrategy.instance.setGetSaTokenConfig(() -> active);
        log.info("[scorpio][auth] SaStrategy.getSaTokenConfig 已安装（SPI={}, customizers={}, autoRenew={}）",
                Objects.nonNull((provider.getIfAvailable())),
                customizers.stream().count(),
                active.getAutoRenew());
    }

    /**
     * 热刷新（仅 SPI 动态项；不重放 Customizer / 钉死 / oauth 覆盖）。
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
        if (Objects.isNull(settings)) {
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
        if (Objects.isNull(settings)) {
            return;
        }
        applyDynamicFields(active, settings);
        logApplied("dynamic");
    }

    /**
     * @return 当前生效 SPI 快照
     */
    public AuthConfig current() {
        return new AuthConfig(
                active.getTokenName(),
                (Objects.isNull((active.getTokenPrefix())) ? "" : (active.getTokenPrefix())),
                active.getTimeout(),
                active.getActiveTimeout(),
                active.getIsConcurrent(),
                active.getIsShare(),
                active.getMaxLoginCount());
    }

    /** 测试/诊断：当前 Config 实例。 */
    public SaTokenConfig activeConfig() {
        return active;
    }

    private void assertSingleSaTokenConfig() {
        String[] names = applicationContext.getBeanNamesForType(SaTokenConfig.class);
        if (names.length != 1) {
            throw new IllegalStateException(
                    "[scorpio][auth] 容器内 SaTokenConfig 必须恰好 1 个（官方 properties Bean），实际="
                            + names.length + " " + String.join(",", names));
        }
    }

    private void runCustomizers() {
        List<SaTokenConfigCustomizer> ordered = new ArrayList<>();
        customizers.orderedStream()
                .sorted(Comparator.comparingInt(SaTokenConfigCustomizer::getOrder))
                .forEach(ordered::add);
        for (SaTokenConfigCustomizer customizer : ordered) {
            customizer.customize(active);
            log.info("[scorpio][auth] SaTokenConfigCustomizer 已应用: {} order={}",
                    customizer.getClass().getSimpleName(), customizer.getOrder());
        }
    }

    private void ensureDynamicActiveTimeoutForDeviceMatrix() {
        Map<String, ScorpioAuthProperties.DeviceTimeout> matrix = authProperties.getTimeout();
        if (Objects.isNull(matrix) || matrix.isEmpty()) {
            return;
        }
        boolean needDynamic = matrix.values().stream().anyMatch(d -> Objects.nonNull(d) && d.getActive() > 0);
        if (needDynamic && !Boolean.TRUE.equals(active.getDynamicActiveTimeout())) {
            active.setDynamicActiveTimeout(true);
            log.info("[scorpio][auth] 设备矩阵含 active>0，已强制 dynamicActiveTimeout=true");
        }
    }

    private @Nullable AuthConfig loadOrNull() {
        AuthConfigProvider spi = provider.getIfAvailable();
        if (Objects.isNull(spi)) {
            return null;
        }
        return spi.load();
    }

    private static void applyRestartFields(SaTokenConfig config, AuthConfig settings) {
        if ((StringUtils.hasText(settings.tokenName()))) {
            config.setTokenName(settings.tokenName().trim());
        }
        if (Objects.nonNull((settings.tokenPrefix()))) {
            config.setTokenPrefix(settings.tokenPrefix().trim());
        }
    }

    private static void applyDynamicFields(SaTokenConfig config, AuthConfig settings) {
        if (Objects.nonNull((settings.timeoutSeconds()))) {
            config.setTimeout(settings.timeoutSeconds());
        }
        if (Objects.nonNull((settings.activeTimeoutSeconds()))) {
            config.setActiveTimeout(settings.activeTimeoutSeconds());
        }
        if (Objects.nonNull((settings.concurrent()))) {
            config.setIsConcurrent(settings.concurrent());
        }
        if (Objects.nonNull((settings.share()))) {
            config.setIsShare(settings.share());
        }
        if (Objects.nonNull((settings.maxLoginCount()))) {
            config.setMaxLoginCount(settings.maxLoginCount());
        }
    }

    private List<String> pendingRestartFields(@Nullable AuthConfig desired) {
        List<String> pending = new ArrayList<>(2);
        if (Objects.isNull(desired)) {
            return pending;
        }
        AuthConfig live = current();
        if ((StringUtils.hasText(desired.tokenName()))
                && !Objects.equals(trimToNull(desired.tokenName()), trimToNull(live.tokenName()))) {
            pending.add(FIELD_TOKEN_NAME);
        }
        if (Objects.nonNull((desired.tokenPrefix()))
                && !Objects.equals((Objects.isNull((desired.tokenPrefix())) ? "" : (desired.tokenPrefix())).trim(),
                (Objects.isNull((live.tokenPrefix())) ? "" : (live.tokenPrefix())).trim())) {
            pending.add(FIELD_TOKEN_PREFIX);
        }
        return pending;
    }

    private static @Nullable String trimToNull(@Nullable String value) {
        if (Objects.isNull(value)) {
            return null;
        }
        return value.trim();
    }

    private void logApplied(String phase) {
        log.info("[scorpio][auth] Sa-Token 设置已应用({})→SaTokenConfig: tokenName={}, prefix={}, "
                        + "timeout={}, activeTimeout={}, concurrent={}, share={}, maxLoginCount={}, "
                        + "dynamicActiveTimeout={}, autoRenew={}",
                phase,
                active.getTokenName(),
                active.getTokenPrefix(),
                active.getTimeout(),
                active.getActiveTimeout(),
                active.getIsConcurrent(),
                active.getIsShare(),
                active.getMaxLoginCount(),
                active.getDynamicActiveTimeout(),
                active.getAutoRenew());
    }
}
