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

    public static final long SUCCESS_CODE = 200L;
    public static final String SUCCESS_MESSAGE = "success";
    public static final long MIN_PAGE_NUM = 1L;
    public static final long DEFAULT_PAGE_SIZE = 10L;
    public static final long MAX_PAGE_SIZE = 500L;
    public static final Long PLATFORM_TENANT_ID = 1L;
    public static final String UTF8 = "UTF-8";
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";
    public static final String DATE_PATTERN = "yyyy-MM-dd";
    public static final String TIME_PATTERN = "HH:mm:ss";
    public static final int BOUNDED_QUEUE_CAPACITY = 1024;
    public static final int VIRTUAL_FALLBACK_POOL_SIZE = 16;
    public static final String ROLE_SUPER_ADMIN = "super_admin";
    public static final String ROLE_TENANT_ADMIN = "tenant_admin";
    public static final String PERMISSION_ALL = "*:*:*";
}
