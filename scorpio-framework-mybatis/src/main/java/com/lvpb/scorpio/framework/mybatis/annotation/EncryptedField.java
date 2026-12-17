package com.lvpb.scorpio.framework.mybatis.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要落库加密的 String 字段。写入时加密，读出时解密；内存中的实体保持明文。
 * 加解密实现是 core {@link com.lvpb.scorpio.framework.core.contract.TextEncryptor}。
 *
 * <p>非 String 在扫描时失败。加密列不能做等值或模糊条件，Wrapper 的条件值不加密。
 * 结果类型为 Map 时不解密。存量密文须已是 FPC1 版本化格式，否则读取失败。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface EncryptedField {
}
