package com.lvpb.scorpio.framework.auth.enums;

/**
 * 端/设备类型（超时矩阵与粗粒度策略档；不作为 OAuth 客户端主键）。
 *
 * <p>多客户端区分用 {@code clientId}（见 {@link com.lvpb.scorpio.framework.auth.session.SessionLoginRequest}）。
 * 有 {@code clientId} 时 Sa-Token deviceType 取 clientId；本枚举只作端类型与超时档兜底。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum ClientType {
    /** 管理端 Web（同端互斥+短会话） */
    ADMIN_WEB,
    /** 移动 App（长会话+免登续签） */
    APP,
    /** 小程序 */
    MINI_PROGRAM,
    /** H5 */
    H5,
    /** 开放 API（机器调用——短会话） */
    OPEN_API
}
