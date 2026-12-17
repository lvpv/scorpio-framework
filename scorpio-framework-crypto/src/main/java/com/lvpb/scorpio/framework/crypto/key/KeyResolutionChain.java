package com.lvpb.scorpio.framework.crypto.key;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.crypto.exception.CryptoReason;
import com.lvpb.scorpio.framework.crypto.spi.KeySource;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * 密钥解析链
 *
 * <p><b>解析语义</b>：全部 {@code KeySource} 按 Ordered 排序，逐源调用
 * {@code resolve()}，首个非 null 命中即返回；全链未命中抛
 * {@link CryptoReason#KEY_NOT_RESOLVED}——fail-closed 红线（不静默
 * 降级为明文/跳过加密）。</p>
 *
 * <p>链上每次加解密都走本方法——各源实现方须自缓存密钥材料。</p>
 *
 * @param sources 全部密钥源（紧凑构造器内排序固化——空链合法，首次解析即 fail-closed）
 * @author lvpb
 * @since 2026-11-27
 */
public record KeyResolutionChain(List<KeySource> sources) {

    /**
     * 紧凑构造器：按 Ordered 排序固化（小值优先——链语义由链自身保证）。
     */
    public KeyResolutionChain {
        sources = sources.stream()
                .sorted(Comparator.comparingInt(KeySource::getOrder))
                .toList();
    }

    /**
     * 解析当前上下文的对称密钥。
     *
     * @return 命中的密钥材料（keyId/Base64 密钥/算法覆盖）
     */
    public KeySource.ResolvedKey resolve() {
        for (KeySource source : sources) {
            KeySource.ResolvedKey key = source.resolve();
            if (Objects.nonNull(key)) {
                return key;
            }
        }
        throw new FrameworkException(CryptoReason.KEY_NOT_RESOLVED);
    }
}