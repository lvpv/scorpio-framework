package com.lvpb.scorpio.framework.core.context;

/**
 * 执行主体类型（封闭枚举，Q-F1-09）
 *
 * <p>五种主体：登录用户 / 服务账号 / 定时任务 / MCP 工具 / 开放 API。</p>
 *
 * @author lvpb
 */
public enum ActorType {

    /**
     * 登录用户（auth 桥接 UserContext）
     */
    USER,

    /**
     * 服务账号（系统间调用）
     */
    SERVICE,

    /**
     * 定时任务（job 执行器写入）
     */
    JOB,

    /**
     * MCP 工具调用
     */
    MCP,

    /**
     * 开放平台 API 调用
     */
    OPENAPI
}
