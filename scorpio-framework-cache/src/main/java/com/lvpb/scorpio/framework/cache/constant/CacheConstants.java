package com.lvpb.scorpio.framework.cache.constant;

import java.util.regex.Pattern;

/**
 * cache 模块常量（24 号规格——Q6 key 契约与 Q3 通道契约的单一事实源）
 *
 * <p>物理 key 四段结构、广播通道名、击穿锁后缀、缓存名校验模式——跨文件契约
 * 全部收敛本类（4.1 纪律）。</p>
 *
 * @author lvpb
 */
public final class CacheConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.cache";

    /**
     * key 命名空间前缀（多项目共用 Redis 的项目级隔离——24 号 Q6）
     */
    public static final String KEY_NAMESPACE = "scorpio";

    /**
     * 身份段：全局档（GLOBAL scope 的 key 身份段）
     */
    public static final String IDENTITY_GLOBAL = "global";

    /**
     * 身份段：租户档前缀（t:{tenantId}）
     */
    public static final String IDENTITY_TENANT_PREFIX = "t:";

    /**
     * 身份段：用户档前缀（t:{tenantId}:u:{userId}）
     */
    public static final String IDENTITY_USER_PREFIX = ":u:";

    /**
     * 身份段：组织档前缀（t:{tenantId}:u:{userId}:o:{orgId}——Q4-Ext 激活组织）
     */
    public static final String IDENTITY_ORG_PREFIX = ":o:";

    /**
     * MULTI 模式失效广播通道后缀（per-cache 通道：{物理前缀}:invalidations——24 号 Q3）
     */
    public static final String INVALIDATION_CHANNEL_SUFFIX = ":invalidations";

    /**
     * 击穿互斥锁后缀（物理 key + ":lock"——24 号击穿互斥机制契约）
     */
    public static final String LOCK_KEY_SUFFIX = ":lock";

    /**
     * 击穿互斥等待超时默认值（秒——等持锁者回填，超时直穿不阻塞）
     */
    public static final int SINGLE_FLIGHT_WAIT_SECONDS = 5;

    /**
     * 参数摘要段长度（16 hex = 64bit——24 号 Q6：单缓存 10^7 量级 key 空间碰撞可忽略）
     */
    public static final int DIGEST_HEX_LENGTH = 16;

    /**
     * 缓存名校验模式（字母数字开头，2~128 位，允许 :._-——对齐 forge 生产语义）
     */
    public static final Pattern CACHE_NAME_PATTERN =
            Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9:._-]{1,127}");

    private CacheConstants() {
    }
}
