package com.lvpb.scorpio.framework.protection.constant;

import java.util.regex.Pattern;

/**
 * protection 模块常量（25 号规格——五域 key 空间与协议契约的单一事实源）
 *
 * <p>五族 key 前缀 + Token 协议头 + 签名四头 + 输入白名单——跨文件契约全部
 * 收敛本类（4.1 纪律）。</p>
 *
 * @author lvpb
 */
public final class ProtectionConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.protection";

    /**
     * key 命名空间根（五族共用）
     */
    public static final String KEY_NAMESPACE = "scorpio:protection";

    /**
     * 幂等域 key 前缀（幂等键/结果/锁共用——后缀区分）
     */
    public static final String IDEMPOTENT_PREFIX = KEY_NAMESPACE + ":idempotent:";

    /**
     * 幂等锁键后缀（幂等键 + ":lock"）
     */
    public static final String IDEMPOTENT_LOCK_SUFFIX = ":lock";

    /**
     * 幂等结果键后缀（幂等键 + ":result"）
     */
    public static final String IDEMPOTENT_RESULT_SUFFIX = ":result";

    /**
     * 幂等执行标记后缀（STRICT 策略——成功后防重窗口标记）
     */
    public static final String IDEMPOTENT_MARK_SUFFIX = ":mark";

    /**
     * 幂等 Token 键前缀（Hash 结构：createTime/status）
     */
    public static final String IDEMPOTENT_TOKEN_PREFIX = KEY_NAMESPACE + ":idempotent:token:";

    /**
     * Token 协议头（TOKEN_REQUIRED 策略——前端取 Token 后随业务请求提交）
     */
    public static final String IDEMPOTENT_TOKEN_HEADER = "X-Idempotent-Token";

    /**
     * Token 格式白名单（防 key 注入——forge SAFE_TOKEN 同款）
     */
    public static final Pattern SAFE_TOKEN_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,128}");

    /**
     * 业务锁 key 前缀（与幂等锁独立键空间——两把锁不混）
     */
    public static final String LOCK_PREFIX = KEY_NAMESPACE + ":lock:";

    /**
     * 限流桶 key 前缀（digest=方法签名+注解参数+key 材料——参数变即换桶）
     */
    public static final String RATE_LIMIT_PREFIX = KEY_NAMESPACE + ":ratelimit:";

    /**
     * 防重放 nonce key 前缀（scorpio:protection:nonce:{appId}:{nonce}）
     */
    public static final String NONCE_PREFIX = KEY_NAMESPACE + ":nonce:";

    /**
     * nonce 格式白名单（forge 同款——8~64 位安全字符集）
     */
    public static final Pattern NONCE_PATTERN = Pattern.compile("[A-Za-z0-9._:-]{8,64}");

    /**
     * 签名协议头四件（调用方传输契约）
     */
    public static final String HEADER_APP_ID = "X-App-Id";

    /**
     * 签名时间戳头（毫秒 epoch）
     */
    public static final String HEADER_TIMESTAMP = "X-Timestamp";

    /**
     * 签名 nonce 头
     */
    public static final String HEADER_NONCE = "X-Nonce";

    /**
     * 签名值头（HMAC-SHA256 hex）
     */
    public static final String HEADER_SIGNATURE = "X-Signature";

    /**
     * 本请求已由调用方完成验签（open Filter 写入）。拦截器见到后不再验第二次，避免 nonce 被占两次。
     */
    public static final String SIGN_VERIFIED_ATTRIBUTE = "scorpio.protection.signature.verified";

    /**
     * 参数摘要长度（sha256 前 16 hex——与 cache Q6 同档：防碰撞预算充足且 key 短）
     */
    public static final int DIGEST_HEX_LENGTH = 16;

    private ProtectionConstants() {
    }
}
