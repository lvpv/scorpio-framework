package com.lvpb.scorpio.framework.log.delivery;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import lombok.extern.slf4j.Slf4j;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 投递路由器（39 号 Q4 降级链的公共承载——批 4 从切面提取，切面与监听器共用）。
 *
 * <p><b>路由规则</b>：DEFAULT → 预解析配置缺省值（构造期 valueOf 一次，
 * 非法配置启动期炸——显式优于隐式）；目标模式投递器在场直路由；
 * <b>缺席降级 ASYNC</b>（RELIABLE 的 mq 缺席场景——Q4 裁决"降档不降
 * 功能"）+ WARN 采样（首条与每百条）+ 计数（自知面）。</p>
 *
 * <p><b>装配契约</b>：SYNC/ASYNC 恒注册（Store 在场即装）；RELIABLE 按
 * mq 在场注册——缺席即走降级分支。</p>
 *
 * @author lvpb
 */
@Slf4j
public class LogDeliveryRouter {

    /**
     * 投递器路由表（模式→实现）
     */
    private final Map<LogDeliveryMode, LogDelivery> deliveries;

    /**
     * 操作日志缺省模式（构造期预解析——避免每次调用重复 valueOf）
     */
    private final LogDeliveryMode defaultOperationMode;

    /**
     * 目标缺席降级计数（自知面）
     */
    private final AtomicLong degradedCount = new AtomicLong();

    /**
     * 构造注入。
     *
     * @param properties  配置面（operation.default-delivery）
     * @param deliveries  投递器列表（装配层按在场条件注册）
     */
    public LogDeliveryRouter(ScorpioLogProperties properties, List<LogDelivery> deliveries) {
        this.deliveries = new LinkedHashMap<>();
        for (LogDelivery delivery : deliveries) {
            this.deliveries.put(delivery.mode(), delivery);
        }
        this.defaultOperationMode = LogDeliveryMode.valueOf(properties.getOperation().getDefaultDelivery());
    }

    /**
     * 路由投递器。
     *
     * <p>降级级联（批 7 测试暴露的防御缺陷修复）：目标模式缺席 → ASYNC
     * → 任一在场投递器（ASYNC 也缺席的非标准部署——优于返回 null 炸
     * 调用方；全空 Router 本不该被构造[Store 缺席防线]）。</p>
     *
     * @param mode 注解/配置声明的模式（可为 DEFAULT）
     * @return 实际投递器（全空时 null——装配契约违约场景）
     */
    public LogDelivery route(LogDeliveryMode mode) {
        LogDeliveryMode resolved = mode == LogDeliveryMode.DEFAULT ? defaultOperationMode : mode;
        LogDelivery delivery = deliveries.get(resolved);
        if (ObjectUtil.isNotNull(delivery)) {
            return delivery;
        }
        long count = degradedCount.incrementAndGet();
        if (count == 1 || count % 100 == 0) {
            log.warn("[scorpio][log] 投递模式 {} 无可用实现（mq 缺席？），降级 ASYNC——累计降级 {} 次",
                    resolved, count);
        }
        LogDelivery fallback = deliveries.get(LogDeliveryMode.ASYNC);
        if (ObjectUtil.isNotNull(fallback)) {
            return fallback;
        }
        return deliveries.values().stream().findFirst().orElse(null);
    }

    /**
     * 补挂投递器。日志配置若早于 mq 完成条件判断，RELIABLE 不会进构造期路由表。
     *
     * @param delivery 投递器
     */
    public void register(LogDelivery delivery) {
        deliveries.put(delivery.mode(), delivery);
    }

    /**
     * 降级次数（自知面——装配层自知日志读取）。
     *
     * @return 目标模式缺席累计降级次数
     */
    public long getDegradedCount() {
        return degradedCount.get();
    }
}
