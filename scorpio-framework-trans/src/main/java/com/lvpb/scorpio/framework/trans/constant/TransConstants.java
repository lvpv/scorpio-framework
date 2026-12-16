package com.lvpb.scorpio.framework.trans.constant;

/**
 * trans 常量。
 *
 * @author lvpb
 */
public final class TransConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.trans";

    /**
     * 字典标签缓存名。{@code DictChangedEvent} 只清这一份。
     */
    public static final String CACHE_NAME_DICT = "scorpio:trans:dict";

    /**
     * 展示名缓存名。字典变更不清这一份。
     */
    public static final String CACHE_NAME_NAME = "scorpio:trans:name";

    /**
     * 无租户时的缓存段。不得写成租户 1。
     */
    public static final String TENANT_GLOBAL = "global";

    /**
     * 有租户时的缓存段前缀（{@code t:{tenantId}}）。
     */
    public static final String TENANT_KEY_PREFIX = "t:";

    /**
     * DisplayNameProvider 类型参考值。业务可以自定名称。
     */
    public static final String TYPE_USER = "user";
    public static final String TYPE_ORG = "org";
    public static final String TYPE_REGION = "region";
    public static final String TYPE_FILE = "file";

    /**
     * 目标字段后缀
     */
    public static final String TARGET_SUFFIX = "Name";

    /**
     * 源字段可剥离后缀（区分大小写）。{@code Type} 不剥离。
     */
    public static final String STRIP_SUFFIX_ID = "Id";
    public static final String STRIP_SUFFIX_CODE = "Code";

    private TransConstants() {
    }
}
