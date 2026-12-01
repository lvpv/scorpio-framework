package com.lvpb.scorpio.framework.cache.client;

import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.type.TypeReference;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 缓存编程门面（24 号 Q1/Q10——受管通道 11 + KV 直通 6，共 17 方法）
 *
 * <p><b>双通道定位</b>：受管通道与注解层共享同一内核（定义注册/身份/key/store/
 * 单飞——语义零分叉），面向复杂场景业务与多视角编排（租户覆盖+全局兜底）；
 * KV 直通面向下游模块（protection nonce / websocket 路由 / 限流计数）——
 * <b>String only</b>，对象一律走受管通道（Q10 裁决）。</p>
 *
 * <p><b>类型语义</b>：受管读取的类型以<b>注册定义为准</b>（Q7 声明类型——valueType
 * 注册时校验），type 参数仅作编译期泛型锚定；同 cacheName 多方法返回类型不一致
 * 会在注册期 fail-fast（同名同类型校验）。</p>
 *
 * <p><b>注册纪律</b>：受管通道的 cacheName 必须先注册（注解声明或 {@link #register}），
 * 未注册即用 fail-fast 拒绝（免疫旧平台"裸 key 直写"撞 key 事故）。</p>
 *
 * @author lvpb
 */
public interface CacheClient {

    // ==================== 受管通道（与注解层同一内核） ====================

    /**
     * 读 + loader 回填（击穿互斥按定义 sync——miss 时单飞执行 loader 回填）。
     *
     * @param <T>       值类型（以注册定义为准——参数仅泛型锚）
     * @param cacheName 缓存名（须已注册）
     * @param key       业务 key（原文——框架 digest 成逻辑 key）
     * @param type      值类型锚（读取类型以注册定义为准）
     * @param loader    回源逻辑（miss 时执行）
     * @return 值（命中或 loader 产出）
     */
    <T> T get(String cacheName, String key, Class<T> type, Supplier<T> loader);

    /**
     * 读 + loader 回填（泛型容器形态——TypeReference 声明复杂泛型）。
     *
     * @param <T>       值类型
     * @param cacheName 缓存名
     * @param key       业务 key
     * @param type      泛型类型锚（List&lt;DictData&gt; 等）
     * @param loader    回源逻辑
     * @return 值
     */
    <T> T get(String cacheName, String key, TypeReference<T> type, Supplier<T> loader);

    /**
     * 纯读（miss 返回 null 不回填——调用方处理）。
     *
     * @param cacheName 缓存名
     * @param key       业务 key
     * @param type      值类型锚
     * @param <T>       值类型
     * @return 命中值；未命中或空值信封均为 null（不区分——需区分走 loader 重载）
     */
    <T> @Nullable T get(String cacheName, String key, Class<T> type);

    /**
     * 写（TTL 按注册定义）。
     *
     * <p><b>null 语义</b>：value=null 且定义 cacheNull=<b>true</b> → 写空值信封
     * （防穿透占位）；cacheNull=<b>false</b> → <b>不写（保留旧值不被覆盖）</b>——
     * 要清除请用 {@link #evict}（显式删除语义，避免"put null 清缓存"的隐式猜谜）。</p>
     *
     * @param cacheName 缓存名
     * @param key       业务 key
     * @param value     值（可 null——按定义 cacheNull 决定占位或不动）
     */
    void put(String cacheName, String key, @Nullable Object value);

    /**
     * 失效单键（MULTI 自动广播）。
     *
     * @param cacheName 缓存名
     * @param key       业务 key
     */
    void evict(String cacheName, String key);

    /**
     * 清空整缓存（MULTI 广播 key=null 整库消息）。
     *
     * @param cacheName 缓存名
     */
    void clear(String cacheName);

    /**
     * 编程注册缓存定义（无注解类的受管使用——注册后受管通道可用）。
     *
     * @param definition 缓存定义（校验同注解注册——名模式/MULTI TTL/同名冲突）
     */
    void register(CacheDefinition definition);

    /**
     * 身份视图（后台任务无登录态时的显式身份——返回绑定身份的视图，非 ThreadLocal）。
     *
     * <p>二元重载覆盖 GLOBAL/TENANT/TENANT_USER 三档；TENANT_USER_ORG 档将因
     * 缺 org 材料穿透（Q4-Ext——需要组织维度视角请用三元重载）。</p>
     *
     * @param tenantId 租户 ID（null=无租户材料——TENANT 档将穿透）
     * @param userId   用户 ID（可 null）
     * @return 绑定身份的客户端视图（原客户端不变）
     */
    CacheClient withIdentity(@Nullable Long tenantId, @Nullable Long userId);

    /**
     * 身份视图（含激活组织——Q4-Ext 多组织工作台场景）。
     *
     * @param tenantId 租户 ID
     * @param userId   用户 ID
     * @param orgId    激活组织 ID（null=TENANT_USER_ORG 档将穿透）
     * @return 绑定三元身份的客户端视图（原客户端不变）
     */
    CacheClient withIdentity(@Nullable Long tenantId, @Nullable Long userId, @Nullable Long orgId);

    /**
     * 全局视角（无身份材料——GLOBAL 缓存正常命中，TENANT 缓存按缺失穿透）。
     *
     * @return 全局视角视图
     */
    CacheClient forGlobal();

    /**
     * 计数快照（六计数——实例本地）。
     *
     * @param cacheName 缓存名
     * @return 计数当前值
     */
    CacheStats stats(String cacheName);

    /**
     * 运维反算（业务 key → 物理存储位置描述——管理端/排障工具消费）。
     *
     * @param cacheName 缓存名
     * @param key       业务 key
     * @return 物理键描述（结构名 + 逻辑键——redis SCAN/读条目定位用）
     */
    String keyOf(String cacheName, String key);

    // ==================== KV 直通（String only——下游模块通道） ====================

    /**
     * 原子占位（setIfAbsent——防重放 nonce 的"首次"判定）。
     *
     * @param key   裸 key（调用方命名空间自担——建议 scorpio: 前缀）
     * @param value 值
     * @param ttl   有效期
     * @return true 占位成功（首次）；false 已存在
     */
    boolean setIfAbsent(String key, String value, Duration ttl);

    /**
     * 写 KV（带 TTL）。
     *
     * @param key   裸 key
     * @param value 值
     * @param ttl   有效期
     */
    void set(String key, String value, Duration ttl);

    /**
     * 读 KV。
     *
     * @param key 裸 key
     * @return 值；不存在 null
     */
    @Nullable
    String get(String key);

    /**
     * 删 KV。
     *
     * @param key 裸 key
     */
    void delete(String key);

    /**
     * 续期（key 不存在返回 false——语义不丢失，修 forge -2 归零坑）。
     *
     * @param key 裸 key
     * @param ttl 新有效期
     * @return true 成功；false key 不存在
     */
    boolean expire(String key, Duration ttl);

    /**
     * 原子计数 + 首次 TTL（固定窗计数器语义——首次自增原子设置 TTL，后续不重置；
     * 滑窗需求 protection 限流落地时另行扩展）。
     *
     * @param key 裸 key
     * @param ttl 首次设置的窗口期
     * @return 自增后的值
     */
    long increment(String key, Duration ttl);

    /*
     * 门面便捷异常（未注册/定义冲突等受管通道误用的统一表达——FrameworkException 别名）。
     *
     * @author lvpb
     * 备注：受管通道误用统一抛 FrameworkException（CacheReason）
     */
}
