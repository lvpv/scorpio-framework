package com.lvpb.scorpio.framework.trans.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 类级翻译启用注解（33 号 Q2——标记在展示 VO 上启用翻译能力）。
 *
 * <p><b>边界</b>：仅可变 class 生效——<b>record 明确不支持</b>（不可变对象
 * {@code Field.set} 必炸；扫描遇 record 类直接跳过静默不炸，javadoc 此处明示）。
 * 展示层 VO 是可变 class 惯例（lombok @Data）——store 层 record 本就不是
 * 翻译的正确位置。嵌套规则：字段类型或集合元素类型是 {@code @Translate}
 * 类才递归进入（Q4 受控递归）。</p>
 *
 * <p><b>ORM 层翻译明确不做</b>（33 号 Q8——展示关切不漏进数据层）：
 * 翻译挂点是展示出口（{@link TranslateResult} 切 VO 返回值），
 * 不提供 mybatis 拦截器形态。</p>
 *
 * @author lvpb
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Translate {

    /**
     * 是否启用当前类的翻译（false=显式关闭——继承场景覆盖用）。
     *
     * @return true 启用
     */
    boolean enabled() default true;
}
