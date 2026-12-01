package com.lvpb.scorpio.framework.oauth.spi;

import org.jspecify.annotations.Nullable;

/**
 * 客户端数据提供者 SPI（18 号规格 Q-O04——归 oauth，按能力激活必需）
 *
 * <p>client 注册/密钥/授权模式/回调白名单归业务持久化（开放平台管理端
 * 维护 sys_client 表）——框架桥转译 SaClientModel。</p>
 *
 * <p>OpenId 双路线（Q-O05）：实现 getOpenid 即 DB 随机串方案；
 * 不实现走框架 hash 兜底。getUnionid 同理。</p>
 *
 * @author lvpb
 */
public interface AuthClientProvider {

    /**
     * 查询 client 配置。
     *
     * @param clientId 客户端 ID
     * @return 配置；未注册返回 null
     */
    @Nullable
    ClientConfig findByClientId(String clientId);

    /**
     * 自定义 OpenId 生成（可选——DB 随机串方案，满足官方五要求含反查）。
     *
     * @param clientId 客户端 ID
     * @param userId   用户 ID
     * @return OpenId；不实现（返回 null）走框架 hash 兜底
     */
    @Nullable
    default String getOpenid(String clientId, Long userId) {
        return null;
    }

    /**
     * 自定义 UnionId 生成（可选——同主体分组）。
     *
     * @param subjectId 主体 ID
     * @param userId   用户 ID
     * @return UnionId；不实现走框架 hash 兜底
     */
    @Nullable
    default String getUnionid(String subjectId, Long userId) {
        return null;
    }
}
