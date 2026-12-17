package com.lvpb.scorpio.framework.core.contract;

/**
 * 密码散列契约。实现由 crypto 模块提供，也可以换成自己的 Bean。
 *
 * <p>这是单向散列，用来保存和校验密码，不能还原明文。与 {@link TextEncryptor} 的可逆加密不同。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public interface PasswordEncoder {

    /**
     * 散列原始密码（存库用）。
     *
     * @param rawPassword 原始密码明文
     * @return 散列值（含盐——BCrypt 形态）
     */
    String encode(String rawPassword);

    /**
     * 校验原始密码与散列值是否匹配（登录验证用）。
     *
     * @param rawPassword  原始密码明文
     * @param encodedHash 已散列的密码（库中存储值）
     * @return true 匹配
     */
    boolean matches(String rawPassword, String encodedHash);
}
