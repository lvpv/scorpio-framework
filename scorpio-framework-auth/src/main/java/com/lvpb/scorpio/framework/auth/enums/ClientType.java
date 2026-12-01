package com.lvpb.scorpio.framework.auth.enums;

/**
 * 客户端设备类型（17 号规格 Q-A04③——device 维度决定互斥策略与超时矩阵）
 *
 * @author lvpb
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
