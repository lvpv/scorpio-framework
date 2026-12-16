package com.lvpb.scorpio.framework.crypto.persistence;

import com.lvpb.scorpio.framework.crypto.util.CryptoStrings;

import com.lvpb.scorpio.framework.crypto.constant.CryptoConstants;
import com.lvpb.scorpio.framework.crypto.enums.SymmetricAlgorithm;
import org.jspecify.annotations.Nullable;

/**
 * 持久化密文格式解析（FPC1——23 号 Q4 裁决 B）
 *
 * <p><b>FPC1 格式</b>：{@code FPC1:{ALGO}:{keyId}:{payload}}（冒号四段——
 * payload 为 Base64(iv ‖ cipher)，与算法层密文形态一致）。</p>
 *
 * <p><b>分类语义</b>（inspect 按当前密钥 keyId 对照）：</p>
 * <ul>
 *   <li>{@link Format#EMPTY} —— 空值（DB 空列，原样保留）</li>
 *   <li>{@link Format#LEGACY} —— 非 FPC1 前缀值：存量明文或旧系统密文
 *   （读取策略归 legacy-read 开关——是否明文透传由迁移窗口决定）</li>
 *   <li>{@link Format#ACTIVE} —— keyId 与当前密钥一致的版本化密文</li>
 *   <li>{@link Format#STALE_KEY} —— 格式合法但 keyId 非当前（轮换后未迁移的行）</li>
 *   <li>{@link Format#UNKNOWN} —— 格式非法（段数/算法/keyId/载荷校验不过）</li>
 * </ul>
 *
 * <p>不可变解析结果，线程安全。</p>
 *
 * @param format       分类
 * @param algorithm    密文头算法码（FPC1 值有值；其余可空）
 * @param keyId        密文头密钥版本（同上）
 * @param payload      密文载荷（LEGACY 值即原值；其余为第四段）
 * @param failureReason UNKNOWN 的失败原因（其余 null）
 * @author lvpb
 */
public record PersistentCiphertext(
        Format format,
        @Nullable String algorithm,
        @Nullable String keyId,
        @Nullable String payload,
        @Nullable String failureReason) {

    /**
     * 解析分类（空值归 EMPTY——不触发链解析）。
     *
     * @param value       待检值（非空由调用方保证；空直归 EMPTY）
     * @param currentKeyId 当前生效密钥版本（解析链 keyId——ACTIVE/STALE 判据；仅 FPC1 值会使用）
     * @return 分类结果
     */
    public static PersistentCiphertext inspect(@Nullable String value, @Nullable String currentKeyId) {
        if (CryptoStrings.isBlank(value)) {
            return new PersistentCiphertext(Format.EMPTY, null, null, null, null);
        }
        String prefix = CryptoConstants.PERSISTENT_FORMAT_VERSION + ":";
        if (!value.startsWith(prefix)) {
            return new PersistentCiphertext(Format.LEGACY, null, null, value, null);
        }
        String[] parts = value.split(":", 4);
        if (parts.length != 4) {
            return new PersistentCiphertext(Format.UNKNOWN, null, null, null, "FPC1 段数不完整");
        }
        String algorithm = parts[1];
        String keyId = parts[2];
        String payload = parts[3];
        try {
            SymmetricAlgorithm.fromCode(algorithm);
        } catch (IllegalArgumentException e) {
            return new PersistentCiphertext(Format.UNKNOWN, algorithm, keyId, payload, "不支持的密文算法: " + algorithm);
        }
        if (!CryptoConstants.KEY_ID_PATTERN.matcher(keyId).matches()) {
            return new PersistentCiphertext(Format.UNKNOWN, algorithm, keyId, payload, "非法 keyId: " + keyId);
        }
        if (CryptoStrings.isBlank(payload)) {
            return new PersistentCiphertext(Format.UNKNOWN, algorithm, keyId, payload, "密文载荷为空");
        }
        if (keyId.equals(currentKeyId)) {
            return new PersistentCiphertext(Format.ACTIVE, algorithm, keyId, payload, null);
        }
        return new PersistentCiphertext(Format.STALE_KEY, algorithm, keyId, payload, null);
    }

    /**
     * 值分类
     */
    public enum Format {

        /**
         * 空值（原样保留）
         */
        EMPTY,
        /**
         * 非 FPC1 值——存量明文/旧系统密文（legacy-read 策略裁决）
         */
        LEGACY,
        /**
         * 当前密钥版本密文（正常态）
         */
        ACTIVE,
        /**
         * 轮换后未迁移的行（fail-closed 拒绝）
         */
        STALE_KEY,
        /**
         * 格式非法
         */
        UNKNOWN
    }
}
