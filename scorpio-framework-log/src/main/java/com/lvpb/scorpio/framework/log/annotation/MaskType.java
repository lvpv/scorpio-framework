package com.lvpb.scorpio.framework.log.annotation;

/**
 * 日志脱敏类型（@LogMask 细粒度声明，规则族映射 crypto
 * DesensitizeService）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum MaskType {

    /**
     * 手机号（138****0000）
     */
    PHONE,

    /**
     * 邮箱（a***@domain）
     */
    EMAIL,

    /**
     * 身份证（前 6 后 4）
     */
    ID_CARD,

    /**
     * 银行卡（前 4 后 4）
     */
    BANK_CARD,

    /**
     * 姓名（张**）
     */
    NAME,

    /**
     * 自定义（crypto 自定义规则）
     */
    CUSTOM
}
