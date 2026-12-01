package com.lvpb.scorpio.framework.crypto.spi;

import com.lvpb.scorpio.framework.crypto.enums.SymmetricAlgorithm;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;

/**
 * 密钥源 SPI（23 号 Q5 留位三保障之一——解析链抽象本轮建）
 *
 * <p><b>链语义</b>：全部源经容器收集按 {@link Ordered} 排序，逐源解析、
 * <b>首个非 null 命中即返回</b>（前源未命中/null 自动落到下一源）。内置两源：</p>
 * <ul>
 *   <li>{@link #ORDER_TENANT}（200）——租户源：租户上下文 + CryptoKeyProvider SPI</li>
 *   <li>{@link #ORDER_GLOBAL}（300）——全局兜底源：配置面 global-key</li>
 * </ul>
 *
 * <p><b>Q5 将来插入位</b>：密钥协商三件套落地时，会话密钥源实现本接口、
 * order 取 {@link #ORDER_SESSION}（100）即自动插入链头——<b>零改造</b>
 * （用户裁决：协商将来必做，本轮仅建抽象）。</p>
 *
 * <p><b>热路径契约</b>（23 号 Q8 同款）：加解密高频调用——实现方必须自缓存
 * 低频变更的密钥材料，禁止每次解析触发 IO。</p>
 *
 * @author lvpb
 */
public interface KeySource extends Ordered {

    /**
     * 会话密钥源链序（将来密钥协商三件套——Q5 预留链头位）
     */
    int ORDER_SESSION = 100;

    /**
     * 租户源链序（内置——租户上下文优先）
     */
    int ORDER_TENANT = 200;

    /**
     * 全局源链序（内置——配置面兜底，永远最后）
     */
    int ORDER_GLOBAL = 300;

    /**
     * 解析当前上下文的对称密钥。
     *
     * @return 密钥材料；null=本源未命中（链上下源继续）
     */
    @Nullable
    ResolvedKey resolve();

    /**
     * 解析结果（密钥材料 + 算法覆盖——链上流动载体）
     *
     * @param keyId             密钥版本标识（非空——FPC1 密文头/轮换追溯）
     * @param base64Key         密钥明文 Base64（非空——信封解包后的形态）
     * @param symmetricAlgorithm 该密钥配套的对称算法；null=跟随全局配置（Q1 混搭裁决）
     */
    record ResolvedKey(
            String keyId,
            String base64Key,
            @Nullable SymmetricAlgorithm symmetricAlgorithm) {
    }
}
