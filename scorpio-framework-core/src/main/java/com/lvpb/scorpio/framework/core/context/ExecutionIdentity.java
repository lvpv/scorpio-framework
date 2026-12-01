package com.lvpb.scorpio.framework.core.context;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.Set;

/**
 * 执行身份（不可变，Q-F1-09）
 *
 * <p>五元组主体模型：{@link ActorType} + actorUserId（人）/ serviceUserId（服务账号）
 * + 客户端三元组（clientId/clientCode/tokenId）+ scopes。auth 负责写入
 * {@link ExecutionIdentityContext} 并桥接 {@link UserContext}；
 * websocket / openapi / mcp 等入口共用本身份模型。</p>
 *
 * @author lvpb
 */
@Getter
@Builder
@AllArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class ExecutionIdentity {

    /**
     * 主体类型（封闭枚举）
     */
    private final ActorType actorType;

    /**
     * 人主体用户 ID（ActorType=USER 时有值）
     */
    private final Long actorUserId;

    /**
     * 服务账号用户 ID（ActorType=SERVICE 时有值）
     */
    private final Long serviceUserId;

    /**
     * 客户端 ID（开放平台/小程序）
     */
    private final Long clientId;

    /**
     * 客户端编码
     */
    private final String clientCode;

    /**
     * 访问令牌 ID（令牌吊销追溯用）
     */
    private final String tokenId;

    /**
     * 授权范围（oauth scopes）
     */
    private final Set<String> scopes;
}
