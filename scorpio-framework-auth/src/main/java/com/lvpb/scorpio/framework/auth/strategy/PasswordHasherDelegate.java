package com.lvpb.scorpio.framework.auth.strategy;

import com.lvpb.scorpio.framework.core.contract.PasswordEncoder;

/**
 * PasswordHasher 的装配桥（包间访问包装——init 在 PasswordHasher 为包私有）
 *
 * <p>AutoConfiguration 所在 config 包不能直接调 strategy 包私有方法——
 * 本桥接类在 strategy 包内公开包装（框架内部通道，非业务 API）。</p>
 *
 * @author lvpb
 */
public final class PasswordHasherDelegate {

    private PasswordHasherDelegate() {
    }

    /**
     * 注入编码器到门面 holder。
     *
     * @param encoder 编码器实现
     */
    public static void init(PasswordEncoder encoder) {
        PasswordHasher.init(encoder);
    }
}
