package com.lvpb.scorpio.framework.auth.satoken;

/**
 * Sa-Token 可运营设置项的生效方式。
 *
 * @author lvpb
 * @since 2026-12-03
 */
public enum SaTokenSettingKind {

    /** 仅启动 bootstrap 写入；热刷只落库，需重启 */
    RESTART,

    /** 热刷写入 {@code SaManager.getConfig()}，后续登录立刻生效 */
    DYNAMIC_GLOBAL,

    /** 热刷同步全局，且登录时经 {@code SaLoginParameter} 盖到单次会话 */
    DYNAMIC_LOGIN
}
