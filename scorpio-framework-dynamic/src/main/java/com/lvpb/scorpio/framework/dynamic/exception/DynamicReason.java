package com.lvpb.scorpio.framework.dynamic.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * dynamic 机制失败原因。
 *
 * @author lvpb
 * @since 2026-12-17
 */
public enum DynamicReason implements FrameworkReason {

    /** 表名或列名不是合法标识符。 */
    IDENTIFIER_INVALID("非法标识符（表名/列名）"),
    /** 标识符不在允许名单里。 */
    IDENTIFIER_NOT_ALLOWED("标识符不在白名单"),
    /** 查询没有投影列。 */
    QUERY_EMPTY_PROJECTION("投影列为空"),
    /** 查询构造超出本模块能力。 */
    QUERY_UNSUPPORTED("不支持的查询构造"),
    /** 动态表操作时没有租户上下文。 */
    TENANT_REQUIRED("动态表操作缺少租户上下文"),
    /** DDL 语句不合法。 */
    DDL_INVALID("动态 DDL 非法");

    private final String message;

    DynamicReason(String message) {
        this.message = message;
    }

    /**
     * 返回模块编号，用于拼异常码。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String module() {
        return "dynamic";
    }

    /**
     * 返回原因短语。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 返回给调用方看的说明。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String message() {
        return message;
    }
}
