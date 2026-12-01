package com.lvpb.scorpio.framework.trans.constant;

/**
 * trans 模块常量（33 号规格——key 空间与协议契约的单一事实源）。
 *
 * @author lvpb
 */
public final class TransConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.trans";

    /**
     * 翻译缓存注册名（Q5——CacheClient 受管通道的编程注册定义名）
     */
    public static final String CACHE_NAME_LABEL = "scorpio:trans:label";

    /**
     * DisplayNameProvider 类型预置约定值（Q3 裁决：常量预置不强制——
     * 业务起任意名也正常工作，此处仅为降低起名心智成本的参考锚）
     */
    public static final String TYPE_USER = "user";
    public static final String TYPE_ORG = "org";
    public static final String TYPE_REGION = "region";
    public static final String TYPE_FILE = "file";

    /**
     * target 缺省推导后缀（Q2 方案 C——追加形态）
     */
    public static final String TARGET_SUFFIX = "Name";

    /**
     * target 有限剥离规则的后缀（Q2 方案 C——区分大小写精确匹配：
     * deptId→deptName / orgCode→orgName；Type 不进规则[userType→userName 是错的]）
     */
    public static final String STRIP_SUFFIX_ID = "Id";
    public static final String STRIP_SUFFIX_CODE = "Code";

    private TransConstants() {
    }
}
