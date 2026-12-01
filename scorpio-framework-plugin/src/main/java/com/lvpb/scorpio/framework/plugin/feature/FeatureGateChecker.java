package com.lvpb.scorpio.framework.plugin.feature;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import lombok.extern.slf4j.Slf4j;

/**
 * FeatureGate 检查器（38 号 Q3 四点门禁之③④——Job/MQ 的公共判定面）。
 *
 * <p><b>③ Job 双层</b>：注册期（任务 Bean 收集时——无功能不注册，任务
 * 物理不存在不进调度列表）+ 执行期（每次执行前——许可过期后已注册的
 * ee. Job 立即停跑不等重启，用户裁决追加的第二层）。
 * <b>④ MQ 注册期</b>：监听器注册前（无功能不订阅——消息不进来；
 * 运行期反订阅登记为升级扩展能力清单第 2 项）。</p>
 *
 * <p>job/mq optional——两个模块不在场时本类仍在（装配层按在场决定
 * 是否接入它们的注册链），检查逻辑本身零模块依赖。</p>
 *
 * @author lvpb
 */
@Slf4j
public final class FeatureGateChecker {

    private FeatureGateChecker() {
    }

    /**
     * 注册期检查（Job 任务注册前/MQ 消费者订阅前）。
     *
     * @param featureGate  门禁
     * @param featureCode  功能码（null=无门禁声明——直通）
     * @param targetName   目标名（日志锚：任务名/消费者名）
     * @return true 可注册（false=不注册——调用方跳过注册）
     */
    public static boolean shouldRegister(FeatureGate featureGate, String featureCode, String targetName) {
        if (ObjectUtil.isNull(featureCode) || featureCode.isBlank()) {
            return true;
        }
        if (featureGate.isEnabled(featureCode)) {
            return true;
        }
        log.info("[scorpio][plugin] 功能未开放跳过注册: target={} feature={}", targetName, featureCode);
        return false;
    }

    /**
     * 执行期检查（Job 每次执行前——双层之第二层）。
     *
     * @param featureGate 门禁
     * @param featureCode 功能码（null=直通）
     * @param targetName  任务名
     * @throws BusinessException PLUGIN_FEATURE_DISABLED（功能已关——执行终止）
     */
    public static void checkBeforeExecute(FeatureGate featureGate, String featureCode, String targetName) {
        if (ObjectUtil.isNull(featureCode) || featureCode.isBlank()) {
            return;
        }
        if (!featureGate.isEnabled(featureCode)) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN,
                    "任务功能未开放，跳过执行: " + targetName + " (" + featureCode + ")", null);
        }
    }
}
