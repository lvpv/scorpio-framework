package com.lvpb.scorpio.framework.crypto.desensitize;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * 脱敏序列化器（Jackson 3——ValueSerializer 内建 createContextual）
 *
 * <p><b>工厂注入姿势</b>：静态持有器（PasswordHasherDelegate 同款先例）——
 * 装配类启动期 {@link #hold} 后全 JVM 序列化生效；<b>不定制任何 ObjectMapper</b>
 * （ forge 属性源 setAttribute 姿势弃用——JsonUtils 单例/业务 mapper/网关层
 * 任意通道零改造通吃，坑⑫互斥问题天然不存在）。</p>
 *
 * <p><b>失败语义 fail-mask</b>：脱敏链路任何异常输出 {@code ***}——<b>永不裸奔
 * 原文</b>（脱敏是防泄露设施，异常时掩码比报错更安全且不破坏序列化）。</p>
 *
 * <p><b>未装配语义</b>：模块未启用/纯单测环境持有器为空 → 原样输出（模块开关
 * 显式退出即特性整体退出——加密同规，文档明示防误解）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class DesensitizeSerializer extends ValueSerializer<String> {

    /**
     * 掩码兜底值（fail-mask——异常永不裸奔）
     */
    private static final String MASK_FALLBACK = "***";

    /**
     * 策略工厂持有器（装配类启动期注入——volatile 保证跨线程可见）
     */
    private static volatile @Nullable DesensitizeStrategyFactory factory;

    private final @Nullable Desensitize annotation;
    private final @Nullable DesensitizeStrategyFactory boundFactory;

    /**
     * Jackson 反射实例化通道（@JsonSerialize using——必须无参构造）。
     */
    public DesensitizeSerializer() {
        this(null, null);
    }

    /**
     * 上下文实例构造（createContextual 走本构造——携带注解与工厂快照）。
     * @param annotation 注解
     * @param boundFactory 工厂快照
     */
    private DesensitizeSerializer(@Nullable Desensitize annotation,
                                  @Nullable DesensitizeStrategyFactory boundFactory) {
        this.annotation = annotation;
        this.boundFactory = boundFactory;
    }

    /**
     * 持有器注入（框架内部——装配类启动期调用一次）。
     *
     * @param strategyFactory 策略工厂
     */
    @FrameworkInternal("仅 crypto 装配类启动期调用，业务禁止")
    public static void hold(DesensitizeStrategyFactory strategyFactory) {
        factory = strategyFactory;
    }

    /**
     * 序列化脱敏（无注解/未装配/未启用原样；异常 fail-mask 输出 ***——永不裸奔）。
     * @param value 值
     * @param generator 生成器
     * @param context 序列化上下文
     */
    @Override
    public void serialize(String value, JsonGenerator generator, SerializationContext context) {
        if (ObjectUtil.isNull(value)) {
            generator.writeNull();
            return;
        }
        if (ObjectUtil.isNull(annotation) || ObjectUtil.isNull(boundFactory) || !annotation.enabled()) {
            // 未装配/未启用：原样输出（模块开关语义——类注解同述）
            generator.writeString(value);
            return;
        }
        try {
            generator.writeString(boundFactory.desensitize(annotation, value));
        } catch (Exception e) {
            log.error("[scorpio] 脱敏失败 fail-mask（type={}，字段值长度 {}）：{}",
                    annotation.type(), StrUtil.length(value), e.getMessage());
            generator.writeString(MASK_FALLBACK);
        }
    }

    /**
     * 按字段注解实例化上下文序列化器（Jackson 3 内建上下文协议）。
     * @param context 序列化上下文
     * @param property 字段属性
     * @return 上下文实例或本实例（透传）
     */
    @Override
    public ValueSerializer<?> createContextual(SerializationContext context,
                                               @Nullable BeanProperty property) {
        if (ObjectUtil.isNull(property)) {
            return this;
        }
        Desensitize found = property.getAnnotation(Desensitize.class);
        DesensitizeStrategyFactory current = factory;
        if (ObjectUtil.isNull(found) || ObjectUtil.isNull(current)) {
            return this;
        }
        return new DesensitizeSerializer(found, current);
    }
}
