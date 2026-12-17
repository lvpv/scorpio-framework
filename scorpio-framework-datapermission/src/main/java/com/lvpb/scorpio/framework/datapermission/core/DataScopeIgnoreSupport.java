package com.lvpb.scorpio.framework.datapermission.core;

/**
 * 跳过标记公开包装（AOP 切面与编程式通道的统一入口）
 *
 * <p>markSkip/clearSkip 在 IgnoreContext 内为包私有（防业务误用泄漏）——
 * 本类作为唯一公开包装（切面所在包不同需桥接）；清理同时清请求级缓存。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class DataScopeIgnoreSupport {

    private DataScopeIgnoreSupport() {
    }

    /**
     * 标记跳过（仅 AOP 切面调用）。
     */
    public static void mark() {
        DataScopeIgnoreContext.internalMark();
    }

    /**
     * 清理全部标记（AOP finally——含请求级缓存）。
     */
    public static void clear() {
        DataScopeIgnoreContext.internalClear();
    }
}
