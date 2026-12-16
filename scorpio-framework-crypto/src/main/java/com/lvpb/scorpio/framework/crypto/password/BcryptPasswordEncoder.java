package com.lvpb.scorpio.framework.crypto.password;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import cn.hutool.crypto.digest.BCrypt;
import com.lvpb.scorpio.framework.core.contract.PasswordEncoder;
import org.jspecify.annotations.Nullable;

/**
 * BCrypt 密码散列默认实现（23 号 Q2——core PasswordEncoder 契约的 crypto 承载）
 *
 * <p><b>归位链</b>：17 号先行 hutool 直引 → 23 号 Q2 用户裁决 SPI 化——auth 的
 * PasswordHasher 门面内部委托本实现（注入 Bean 或静态兜底双通道），业务可覆盖
 * PasswordEncoder Bean 换 Argon2 等替代算法（可让渡兑现）。</p>
 *
 * <p><b>静态兜底</b>：{@link #INSTANCE} 供 auth 的门面在无容器环境（纯单测）
 * 直接引用——crypto 不提供静态工具（收敛到实现类一个入口）。</p>
 *
 * @author lvpb
 */
public class BcryptPasswordEncoder implements PasswordEncoder {

    /**
     * 无容器环境兜底实例（auth 门面引用——单测/静态工具场景）
     */
    public static final BcryptPasswordEncoder INSTANCE = new BcryptPasswordEncoder();

    /**
     * 静态工厂（Provider 方法引用通道——auth 装配经方法引用取兜底实例）。
     *
     * @return 兜底实例
     */
    public static BcryptPasswordEncoder instance() {
        return INSTANCE;
    }

    /**
     * BCrypt 散列（自带盐——同密码两次产出不同）。
     * @param rawPassword 明文（可空）
     * @return 散列（$2 前缀）
     */
    @Override
    public String encode(@Nullable String rawPassword) {
        if (CryptoStrings.isBlank(rawPassword)) {
            throw new IllegalArgumentException("密码不可为空");
        }
        return BCrypt.hashpw(rawPassword);
    }

    /**
     * BCrypt 校验（null 安全恒 false）。
     * @param rawPassword 明文（可空）
     * @param encodedHash 存储散列
     * @return true 匹配
     */
    @Override
    public boolean matches(@Nullable String rawPassword, @Nullable String encodedHash) {
        if (CryptoStrings.isBlank(rawPassword) || CryptoStrings.isBlank(encodedHash)) {
            return false;
        }
        return BCrypt.checkpw(rawPassword, encodedHash);
    }
}
