package com.lvpb.scorpio.framework.trans.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * trans 配置面（33 号 Q10——十一项，四开关独立）。
 *
 * <p><b>四开关语义</b>：enabled（模块总闸）/ dict-store-enabled（字典引表）/
 * cache-enabled（缓存总闸）/ mask·permission-enabled（治理双开关——管注解
 * 治理位生效性）。每档能力独立启停——与 excel 三开关/file simple-mode 同构的
 * 档位哲学第五次应用。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.trans")
public class ScorpioTransProperties {

    /**
     * 模块总开关（缺省 true）
     */
    private boolean enabled = true;

    /**
     * 字典两表官方实现开关（Q9——缺省 false：A 场景零表零负担；
     * 开启得官方字典 Provider（StoreDictLabelProvider——B-5-5 削面：Store
     * 实现归能力中心/业务注册，DictDataStore 缺席时防线显式失败；
     * 业务自定义 Provider Bean 恒优先）
     */
    private boolean dictStoreEnabled = false;

    /**
     * 翻译缓存总开关（Q5——缺省 true；关闭则每次批查直打 Provider）
     */
    private boolean cacheEnabled = true;

    /**
     * 缓存 TTL（Q5——CacheClientTransCache 受管通道注册定义用；缺省 5m）
     */
    private Duration cacheTtl = Duration.ofMinutes(5);

    /**
     * 未知值策略（Q7——四态；KEEP_VALUE 缺省：脏值原样透出页面可见）
     */
    private UnknownValuePolicy unknownValuePolicy = UnknownValuePolicy.KEEP_VALUE;

    /**
     * PLACEHOLDER 态文案（Q7——缺省"未知"）
     */
    private String placeholderText = "未知";

    /**
     * Provider 异常严格模式（Q7——缺省 false fail-open 不炸主查询；
     * true 时抛 TRANS_PROVIDER_FAILED——仅内部对账类场景，C 端禁用）
     */
    private boolean strictProviderErrors = false;

    /**
     * 批查分片上限（Q4——缺省 1000：IN 查询 SQL 代价拐点经验值）
     */
    private int maxBatchSize = 1000;

    /**
     * 嵌套递归深度上限（Q4——缺省 3；<b>语义精确定义</b>[评审 P2-8 明示]：
     * 顶层对象 depth=0，每进入一层嵌套 +1，depth &gt; max 即停——即缺省 3
     * 允许"顶层+3 层嵌套"共 4 层对象图（行→明细→商品→分类恰好触顶）；
     * 超深 warn+停止该分支递归 fail-open 不炸主查询）。
     */
    private int maxDepth = 3;

    /**
     * 脱敏协作开关（Q6——缺省 false：maskType 配了也不生效——A 场景零治理负担）
     */
    private boolean maskEnabled = false;

    /**
     * 权限协作开关（Q6——缺省 false：permissionCode 配了也不生效）
     */
    private boolean permissionEnabled = false;
    /**
     * 未知值策略四态（Q7）。
     */
    public enum UnknownValuePolicy {

        /**
         * 保留原值（缺省——脏数据页面可见暴露数据问题）
         */
        KEEP_VALUE,

        /**
         * 置 null（前端显示空）
         */
        NULL,

        /**
         * 置空串（与 null 的序列化差异场景）
         */
        EMPTY,

        /**
         * 占位文案（placeholder-text 可配）
         */
        PLACEHOLDER
    }
}
