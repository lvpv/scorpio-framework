package com.lvpb.scorpio.framework.auth.strategy;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.contract.PasswordEncoder;
import com.lvpb.scorpio.framework.crypto.password.BcryptPasswordEncoder;
import org.jspecify.annotations.NonNull;

/**
 * 密码散列门面（17 号 Q-A05④ 先行 → 23 号 Q2 归位改造——SPI 化）
 *
 * <p><b>归位契约</b>（2026-11-01 用户裁决 A1）：静态调用面保持不变（调用方零改动），
 * 内部经 holder 委托注入的 {@link PasswordEncoder} Bean（crypto 的
 * BcryptPasswordEncoder 默认实现——业务覆盖 Bean 即换算法）；
 * 无容器环境（纯单测）兜底 {@link BcryptPasswordEncoder#INSTANCE}。</p>
 *
 * <p><b>依赖归位</b>：auth 的 hutool-crypto 白名单项移除——加密体系集中 crypto，
 * auth 依赖 core 契约 + crypto 默认实现（BCrypt 列在 crypto 能力清单——用户原设计）。</p>
 *
 * @author lvpb
 */
public final class PasswordHasher {

    /**
     * holder——由 AutoConfiguration 启动期注入 PasswordEncoder Bean（volatile 防指令重排）
     */
    private static volatile PasswordEncoder injected;

    private PasswordHasher() {
    }

    /**
     * 注入 PasswordEncoder（crypto 装配调用——框架内部方法）
     *
     * @param encoder 注入的编码器实现
     */
    static void init(PasswordEncoder encoder) {
        injected = encoder;
    }

    /**
     * 散列密码（注册/改密场景）。
     *
     * @param rawPassword 明文密码（非 null）
     * @return 密码散列值
     */
    public static String hash(@NonNull String rawPassword) {
        return resolve().encode(rawPassword);
    }

    /**
     * 校验密码（登录场景）。
     *
     * @param rawPassword  用户提交的明文
     * @param password 存储的密码（哈希）
     * @return true 表示匹配
     */
    public static boolean verify(@NonNull String rawPassword, @NonNull String password) {
        return resolve().matches(rawPassword, password);
    }

    /**
     * 解析（注入 Bean 优先——容器环境；兜底静态实例——无容器单测环境）。
     */
    private static PasswordEncoder resolve() {
        PasswordEncoder current = injected;
        if (ObjectUtil.isNotNull(current)) {
            return current;
        }
        return BcryptPasswordEncoder.INSTANCE;
    }
}
