package com.lvpb.scorpio.framework.log.model;

/**
 * 安全事件类型。由编程式 API 写入。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum SecurityEventType {

    /**
     * 登录失败（超阈值告警场景）
     */
    LOGIN_FAILED,

    /**
     * 账号锁定
     */
    ACCOUNT_LOCKED,

    /**
     * 越权访问
     */
    PERMISSION_DENIED,

    /**
     * 限流触发
     */
    RATE_LIMITED,

    /**
     * 重放攻击拒绝
     */
    REPLAY_REJECTED,

    /**
     * CSRF 拒绝
     */
    CSRF_REJECTED,

    /**
     * 可疑 IP
     */
    SUSPICIOUS_IP,

    /**
     * 密钥轮换
     */
    SECRET_ROTATED
}
