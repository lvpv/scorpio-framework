package com.lvpb.scorpio.framework.core.contract;

/**
 * 密码散列契约（23 号规格 Q2——2026-11-01 用户裁决 SPI 化归位，BCrypt 从 auth hutool 直引迁 crypto）
 *
 * <p><b>上收目的</b>（TextEncryptor 同款第三件契约）：密码散列算法可让渡可替换——
 * 契约在 core（auth/sso 等消费方依赖本接口），实现在 crypto（BcryptPasswordEncoder 默认），
 * 业务可覆盖 Bean 换 Argon2 等替代算法。</p>
 *
 * <p><b>与加密的区别</b>：单向慢散列（验证密码用，不可逆）≠ 可逆加密（TextEncryptor）。
 * 默认实现 BCrypt（hashpw/checkpw）——业界密码散列标准，故意慢（防爆破）。</p>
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
