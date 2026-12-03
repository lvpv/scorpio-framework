package com.lvpb.scorpio.framework.core.constant;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * core 通用常量。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CommonConstants {

    /** 统一成功响应码 */
    public static final long SUCCESS_CODE = 200L;

    /** 统一成功默认文案 */
    public static final String SUCCESS_MESSAGE = "success";

    /** 最小页码（从 1 起） */
    public static final long MIN_PAGE_NUM = 1L;

    /** 默认每页条数 */
    public static final long DEFAULT_PAGE_SIZE = 10L;

    /** 每页条数上限 */
    public static final long MAX_PAGE_SIZE = 500L;

    /** 平台/单租户部署默认租户 ID */
    public static final Long PLATFORM_TENANT_ID = 1L;

    /** UTF-8 字符集名 */
    public static final String UTF8 = "UTF-8";

    /** 日期时间格式 {@code yyyy-MM-dd HH:mm:ss} */
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    /** 日期格式 {@code yyyy-MM-dd} */
    public static final String DATE_PATTERN = "yyyy-MM-dd";

    /** 时间格式 {@code HH:mm:ss} */
    public static final String TIME_PATTERN = "HH:mm:ss";

    /** 有界队列缺省容量（待常量整顿，可能迁出） */
    public static final int BOUNDED_QUEUE_CAPACITY = 1024;

    /** 虚拟线程回退池缺省大小（待常量整顿，可能迁出） */
    public static final int VIRTUAL_FALLBACK_POOL_SIZE = 16;

    /** 超级管理员角色标识 */
    public static final String ROLE_SUPER_ADMIN = "super_admin";

    /** 租户管理员角色标识 */
    public static final String ROLE_TENANT_ADMIN = "tenant_admin";

    /** 全权限通配符 */
    public static final String PERMISSION_ALL = "*:*:*";
}
