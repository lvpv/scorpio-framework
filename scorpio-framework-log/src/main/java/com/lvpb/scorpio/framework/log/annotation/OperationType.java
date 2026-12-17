package com.lvpb.scorpio.framework.log.annotation;

/**
 * 操作类型（全量十五值：业务显式声明不再 URL 猜测）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum OperationType {

    /**
     * 创建
     */
    CREATE,

    /**
     * 更新
     */
    UPDATE,

    /**
     * 删除
     */
    DELETE,

    /**
     * 查询（显式声明的查询才记——默认不记）
     */
    QUERY,

    /**
     * 导入
     */
    IMPORT,

    /**
     * 导出
     */
    EXPORT,

    /**
     * 审批通过
     */
    APPROVE,

    /**
     * 审批拒绝
     */
    REJECT,

    /**
     * 发起
     */
    START,

    /**
     * 完成
     */
    COMPLETE,

    /**
     * 取消
     */
    CANCEL,

    /**
     * 转办/分配
     */
    ASSIGN,

    /**
     * 登录
     */
    LOGIN,

    /**
     * 登出
     */
    LOGOUT,

    /**
     * 其他
     */
    OTHER
}
