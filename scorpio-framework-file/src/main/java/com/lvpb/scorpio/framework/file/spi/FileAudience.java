package com.lvpb.scorpio.framework.file.spi;

import org.springframework.util.StringUtils;
/**
 * 文件受众（契约 23）。
 *
 * <p>缺省 {@link #PRIVATE}。PUBLIC / TENANT 须上传时显式指定。</p>
 *
 * @author lvpb
 * @since 2026-12-13
 */
public enum FileAudience {

    /** 匿名可读（须显式）。写删仍仅上传者 / Grant DELETE / file:admin */
    PUBLIC,

    /** 本租户已登录成员可读 */
    TENANT,

    /** 上传者 / Grant READ / file:admin 可读 */
    PRIVATE;

    /**
     * @param raw 库存或请求字符串
     * @return 受众；空或无法识别为 PRIVATE
     */
    public static FileAudience fromStored(String raw) {
        if (!StringUtils.hasText(raw)) {
            return PRIVATE;
        }
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return PRIVATE;
        }
    }
}
