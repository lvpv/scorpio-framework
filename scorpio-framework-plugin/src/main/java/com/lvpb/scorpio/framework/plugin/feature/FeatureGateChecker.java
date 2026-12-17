package com.lvpb.scorpio.framework.plugin.feature;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

/**
 * Job / MQ 调用的无状态判定。空白功能码表示没有声明，直接放行。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public final class FeatureGateChecker {

    private FeatureGateChecker() {
    }

    /**
     * @param featureGate 门禁
     * @param featureCode 功能码；空则放行
     * @param targetName  日志里的目标名
     * @return false 表示不要注册
     */
    public static boolean shouldRegister(FeatureGate featureGate, String featureCode, String targetName) {
        if (!StringUtils.hasText(featureCode)) {
            return true;
        }
        if (featureGate.isEnabled(featureCode)) {
            return true;
        }
        log.info("[scorpio][plugin] 功能未开放跳过注册: target={} feature={}", targetName, featureCode);
        return false;
    }

    /**
     * @param featureGate 门禁
     * @param featureCode 功能码；空则放行
     * @param targetName  任务名
     */
    public static void checkBeforeExecute(FeatureGate featureGate, String featureCode, String targetName) {
        if (!StringUtils.hasText(featureCode)) {
            return;
        }
        if (!featureGate.isEnabled(featureCode)) {
            throw new FrameworkException(PluginReason.PLUGIN_FEATURE_DISABLED,
                    "任务功能未开放，跳过执行: " + targetName + " (" + featureCode + ")");
        }
    }
}
