package com.lvpb.scorpio.framework.crypto.enums;

/**
 * 加密能力三分类（23 号规格 Q1——按用途独立配置混搭的载体）
 *
 * <p>分类与配置面一一对应：scorpio.crypto.symmetric-algorithm / asymmetric-algorithm / hash-algorithm
 * 三项独立配置、任意混搭（SM4+RSA+SM3 完全合法——用户裁定无"栈"抽象层）。</p>
 *
 * @author lvpb
 */
public enum CryptoCategory {

    /**
     * 对称加密（可逆——数据加密主力：落库密文/字段加密）
     */
    SYMMETRIC("symmetric-algorithm"),
    /**
     * 非对称加密（可逆——密钥协商/签名场景用；Q5 裁决协商将来做，算法层先备）
     */
    ASYMMETRIC("asymmetric-algorithm"),
    /**
     * 散列（不可逆——摘要/完整性校验）
     */
    HASH("hash-algorithm");

    /**
     * 配置键（scorpio.crypto.* 三分类子键）
     */
    private final String configKey;

    CryptoCategory(String configKey) {
        this.configKey = configKey;
    }

    /**
     * 配置面键名。
     *
     * @return scorpio.crypto.{key}
     */
    public String configKey() {
        return configKey;
    }
}
