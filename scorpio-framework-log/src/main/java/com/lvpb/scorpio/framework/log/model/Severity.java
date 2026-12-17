package com.lvpb.scorpio.framework.log.model;

/**
 * 安全日志严重级。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum Severity {

    /**
     * 信息（记录性安全事件——密钥轮换）
     */
    INFO,

    /**
     * 警告（可疑行为——连续失败登录）
     */
    WARN,

    /**
     * 严重（攻击确认——重放/CSRF 命中）
     */
    CRITICAL
}
