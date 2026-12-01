package com.lvpb.scorpio.framework.log.model;

/**
 * 安全日志严重级（39 号 Q6）。
 *
 * @author lvpb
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
