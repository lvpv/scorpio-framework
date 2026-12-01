package com.lvpb.scorpio.framework.trans.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 字段级翻译注解（33 号 Q2——与 @ExcelColumn 治理位同构）。
 *
 * <p><b>参数面</b>：{@code dictType} 或 {@code type} 二选一（都配 fail-fast
 * ——校验在元数据解析期非运行期）；{@code target} 缺省走有限剥离规则推导
 * （Q2 方案 C——末尾 Id/Code 剥后缀加 Name，其他追加 Name；推导目标字段
 * 不存在 warn+静默跳过，使用者显式指定修正）；{@code joinSeparator}
 * 多值翻译（Q2 归一化模型——非空时按分隔符拆值批量翻译按序拼接，单字符
 * 逗号/分号/竖线）；治理位 {@code maskType}/{@code permissionCode}
 * （Q6——双开关缺省 false 时配了也不生效）。</p>
 *
 * <p><b>源值归一化</b>（Q2 用户裁决——TypeHandler 管转换 trans 管翻译）：
 * String+joinSeparator 非空 → 按分隔符拆值列表；Collection/数组 → 直接
 * 迭代；其他 → 单元素。回填按 target 声明类型分派：String → 分隔符拼接；
 * Collection → 逐元素保序。JSON 数组字符串不解析（MyBatis TypeHandler
 * 标准职责——DB JSON 串→TypeHandler→List→trans 从 List 接手）。</p>
 *
 * @author lvpb
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface TranslateField {

    /**
     * 字典类型（字典翻译——DictLabelProvider 的分组键）。
     *
     * @return 字典类型编码（空=不用字典）
     */
    String dictType() default "";

    /**
     * 展示名类型（关联表翻译——DisplayNameProvider 的注册键；
     * 常量参考 TransConstants.TYPE_* 预置值但任意自定义名均可）。
     *
     * @return 类型注册键（空=不用展示名）
     */
    String type() default "";

    /**
     * 目标字段名（缺省空=有限剥离规则推导：末尾 Id/Code 剥后缀加 Name，
     * 其他追加 Name——Q2 方案 C）。
     *
     * @return 目标字段名（空=推导）
     */
    String target() default "";

    /**
     * 多值分隔符（缺省空=单值翻译；非空时按此拆源值批量翻译按序拼接
     * 回填——单字符逗号/分号/竖线，不支持正则）。
     *
     * @return 分隔符（空=单值）
     */
    String joinSeparator() default "";

    /**
     * 脱敏类型（Q6 治理位——mask-enabled 开启生效；复用 crypto
     * DesensitizeService 规则）。
     *
     * @return 脱敏类型码（空=不脱敏）
     */
    String maskType() default "";

    /**
     * 字段权限码（Q6 治理位——permission-enabled 开启生效；
     * UserContext.hasPermission 判据，无权不翻译 target 置 null+info 日志）。
     *
     * @return 权限码（空=不校验）
     */
    String permissionCode() default "";
}
