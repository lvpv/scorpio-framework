package com.lvpb.scorpio.framework.mybatis.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 落库字段加密注解（23 号 Q3 裁决 A——MyBatis 拦截器路径）
 *
 * <p><b>语义</b>：标注实体 String 字段——写库经 {@code core.TextEncryptor} 加密
 * （拦截 ParameterHandler，业务对象保持明文不感知），读库自动解密
 * （拦截 ResultSetHandler）。实现由 crypto 模块提供（FPC1 版本化密文），
 * <b>本模块只依赖 core 契约</b>——互不相识只指向 core。</p>
 *
 * <p><b>使用约束</b>（拦截器路径的固有边界）：</p>
 * <ul>
 *   <li>仅支持 String 字段（扫描期非 String 即抛错 fail-fast）</li>
 *   <li>加密列<b>不支持等值/模糊查询条件</b>（随机 IV 密文不可比较）——
 *   QueryWrapper/UpdateWrapper 的 set/eq 值不参与加密</li>
 *   <li>结果类型为 Map 的查询不参与解密（仅实体结果映射）</li>
 *   <li>存量明文列迁移窗口需开启 {@code scorpio.crypto.legacy-read-enabled}
 *   （默认 fail-closed 拒读）</li>
 * </ul>
 *
 * <p>领域注解不带品牌前缀（12 号命名基线）。</p>
 *
 * @author lvpb
 */
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface EncryptedField {
}
