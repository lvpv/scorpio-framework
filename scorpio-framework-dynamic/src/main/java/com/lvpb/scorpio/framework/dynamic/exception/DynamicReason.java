package com.lvpb.scorpio.framework.dynamic.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * dynamic 机制失败原因。
 */
public enum DynamicReason implements FrameworkReason {

    IDENTIFIER_INVALID("非法标识符（表名/列名）"),
    IDENTIFIER_NOT_ALLOWED("标识符不在白名单"),
    QUERY_EMPTY_PROJECTION("投影列为空"),
    QUERY_UNSUPPORTED("不支持的查询构造"),
    TENANT_REQUIRED("动态表操作缺少租户上下文"),
    DDL_INVALID("动态 DDL 非法");

    private final String message;

    DynamicReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "dynamic";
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
