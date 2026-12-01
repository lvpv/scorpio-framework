package com.lvpb.scorpio.framework.log.model;

/**
 * 登录类型（39 号 Q6——36 号卡 5.2 八值；Replaced 归 Kickout 近似语义、
 * Disable/Unlock 待 auth 事件演进——39 号 Q5 登记缺口）。
 *
 * @author lvpb
 */
public enum LoginType {

    /**
     * 登录成功
     */
    LOGIN,

    /**
     * 登录失败
     */
    LOGIN_FAILED,

    /**
     * 登出
     */
    LOGOUT,

    /**
     * 踢下线（含顶下线近似语义）
     */
    KICKOUT,

    /**
     * 注册
     */
    REGISTER,

    /**
     * 刷新令牌
     */
    REFRESH
}
