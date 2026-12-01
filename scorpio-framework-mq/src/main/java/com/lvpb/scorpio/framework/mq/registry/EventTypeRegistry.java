package com.lvpb.scorpio.framework.mq.registry;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 事件类型注册表（27 号 Q7——eventType → Class 反序列化映射）
 *
 * <p><b>构建</b>：装配期一次性扫描构建（不可变——运行期只读）；三态扫描规则见
 * 装配类：带 @DomainEventType 注册+查重、无注解跳过（仅 LOCAL 合法）、
 * 重复码启动失败。</p>
 *
 * <p><b>消费</b>：投递端（调度器/广播订阅端）收到 payload 后按 eventType 反查
 * Class 反序列化——查不到即毒消息（调度投递直 DEAD、广播丢弃+ERROR）。</p>
 *
 * @author lvpb
 */
public final class EventTypeRegistry {

    private final Map<String, Class<? extends DomainEvent>> mapping;

    /**
     * 构建注册表。
     *
     * @param mapping 类型码 → 事件类（拷贝快照）
     */
    public EventTypeRegistry(Map<String, Class<? extends DomainEvent>> mapping) {
        this.mapping = new ConcurrentHashMap<>(mapping);
    }

    /**
     * 框架模块装配期追加注册（28 号 open §八-⑧：event-packages 不含框架包——
     * open 审计事件经本方法自报；重复码冲突抛 IllegalStateException fail-fast）。
     *
     * @param eventType 类型码
     * @param eventClass 事件类
     * @return 追加条数（已存在且同类 0/冲突拒绝启动 1/新增 1）
     */
    public int register(String eventType, Class<? extends DomainEvent> eventClass) {
        Class<? extends DomainEvent> previous = mapping.putIfAbsent(eventType, eventClass);
        if (ObjectUtil.isNotNull(previous) && previous != eventClass) {
            throw new IllegalStateException("事件类型码冲突（框架模块自报注册）: " + eventType
                    + " -> " + eventClass.getName() + " vs " + previous.getName());
        }
        return ObjectUtil.isNull(previous) ? 1 : 0;
    }

    /**
     * 类型码反查事件类。
     *
     * @param eventType 事件类型码
     * @return 事件类；null=未注册（毒消息——调用方按语义处置）
     */
    public @Nullable Class<? extends DomainEvent> resolve(@Nullable String eventType) {
        return mapping.get(eventType);
    }

    /**
     * 注册表规模（启动自知日志用）。
     *
     * @return 已注册事件类型数
     */
    public int size() {
        return mapping.size();
    }
}
