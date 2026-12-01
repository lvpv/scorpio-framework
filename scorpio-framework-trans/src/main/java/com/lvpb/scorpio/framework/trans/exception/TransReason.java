package com.lvpb.scorpio.framework.trans.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * trans 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum TransReason implements FrameworkReason {

    /** 翻译模块未启用 */
    TRANS_NOT_ENABLED("翻译模块未启用"),
    /** 翻译字段配置冲突：dictType 与 type 只能二选一 */
    TRANS_FIELD_CONFIG_CONFLICT("翻译字段配置冲突：dictType 与 type 只能二选一"),
    /** 展示名 Provider 类型注册冲突 */
    TRANS_PROVIDER_TYPE_CONFLICT("展示名 Provider 类型注册冲突"),
    /** 翻译数据源查询失败 */
    TRANS_PROVIDER_FAILED("翻译数据源查询失败"),
    /** 字典能力需持久化支撑——请由能力中心提供实现（CenterDictDataStore/CenterDictTypeStore）或注册自定义 Store Bean，或关闭 scorpio.trans.dict-store-enabled */
    TRANS_DICT_STORE_REQUIRED("字典能力需持久化支撑——请由能力中心提供实现（CenterDictDataStore/CenterDictTypeStore）或注册自定义 Store Bean，或关闭 scorpio.trans.dict-store-enabled");

    private final String message;

    TransReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "trans";
    }

    @Override
    public String reason() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
