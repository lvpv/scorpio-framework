package com.lvpb.scorpio.framework.crypto.desensitize;

import com.fasterxml.jackson.annotation.JacksonAnnotationsInside;
import tools.jackson.databind.annotation.JsonSerialize;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 字段脱敏注解（23 号 Q8——Jackson 序列化层；Q3+Q7 联动红利：Jackson 层只有
 * 脱敏无字段加密，forge 坑⑫互斥问题天然消失）
 *
 * <p>标注实体 String 字段——HTTP 出参序列化时自动掩码（任意 ObjectMapper 生效：
 * 经 {@code @JsonSerialize(using)} 元注解驱动，不劫持不定制全局 mapper）。
 * 类型引用 {@link DesensitizeConstants} 内置十种或业务自定义常量。</p>
 *
 * <p><b>双通道</b>（Q8-Ext 2026-11-02 用户裁决）：本注解为静态通道——写码时定死，
 * 方便开发者直接用；低代码等运行时配置场景走 {@link DesensitizeService}
 * 编程式门面（配置驱动动态加载脱敏规则）。</p>
 *
 * <p>领域注解不带品牌前缀（12 号命名基线）。</p>
 *
 * @author lvpb
 */
@Documented
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@JacksonAnnotationsInside
@JsonSerialize(using = DesensitizeSerializer.class)
public @interface Desensitize {

    /**
     * 脱敏类型（默认参数化自定义）。
     *
     * @return 类型码（String 扩展位——业务自定义类型直接引用己方常量）
     */
    String type() default DesensitizeConstants.CUSTOM;

    /**
     * 前置保留长度（type=CUSTOM 且无同码策略时生效）。
     *
     * @return 保留长度
     */
    int prefixKeep() default 0;

    /**
     * 后置保留长度（同上）。
     *
     * @return 保留长度
     */
    int suffixKeep() default 0;

    /**
     * 隐藏后 N 位（type=HIDE_SUFFIX 且无同码策略时生效——从尾部起算变长安全；
     * N >= 值长度时全掩，N <= 0 抛错拒绝静默原样——fail-mask 序列化层输出 ***）。
     *
     * @return 隐藏位数（0=未启用该语义）
     */
    int hideLast() default 0;

    /**
     * 掩码替换字符（CUSTOM/HIDE_SUFFIX 参数化语义共用）。
     *
     * @return 替换字符
     */
    char replaceChar() default '*';

    /**
     * 是否启用（false=原样输出——字段级开关）。
     *
     * @return true 启用
     */
    boolean enabled() default true;
}
