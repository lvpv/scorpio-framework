package com.lvpb.scorpio.framework.oauth.core;

import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.oauth.spi.AuthClientProvider;
import com.lvpb.scorpio.framework.oauth.spi.ClientConfig;
import cn.dev33.satoken.oauth2.data.loader.SaOAuth2DataLoader;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import org.jspecify.annotations.Nullable;
import cn.hutool.core.util.ObjectUtil;

/**
 * Client 桥（18 号规格 Q-O04②——六桥之一）
 *
 * <p>ClientConfig（scorpio record）→ SaClientModel（Sa-Token 内部模型）
 * 全量转译——SaClientModel 不外泄（三面分治：数据面归 SPI）。
 * trusted/subjectId/allowGrantTypes/scopes/redirectUris/timeout 全量映射。</p>
 *
 * <p><b>双路线兼容</b>（v1.3——2026-11-01 边界审查修复）：AuthClientProvider
 * 未实现或返回 null 时，回退官方 yml 注册路线（{@code super.getClientModel}
 * ——官方 default 实证：{@code SaOAuth2Manager.getServerConfig().getClients().get(id)}，
 * 即 {@code sa-token.oauth2-server.clients.*} 绑定 Map）；SPI 优先、yml 兼底，
 * 双路线均空才触发红线（AutoConfiguration 判定）。</p>
 *
 * <p>OpenId/UnionId 双路线（Q-O05）：AuthClientProvider 实现了 getOpenid
 * 则转译（DB 随机串方案），否则走 Sa-Token 内置 hash 兼底。</p>
 *
 * @author lvpb
 */
public class ClientDataLoaderBridge implements SaOAuth2DataLoader {

    private final @Nullable AuthClientProvider clientProvider;

    /**
     * 构造注入（v1.3：可空——SPI 未实现时纯 yml 路线）。
     *
     * @param clientProvider 客户端数据 SPI（可空）
     */
    public ClientDataLoaderBridge(@Nullable AuthClientProvider clientProvider) {
        this.clientProvider = clientProvider;
    }

    /**
     * 查询 client 模型（SaOAuth2DataLoader 协议端点数据源）。
     *
     * @param clientId 客户端 ID
     * @return SaClientModel；未注册返回 null
     */
    @Override
    @Nullable
    public SaClientModel getClientModel(String clientId) {
        // SPI 路线（优先）：DB 化注册表查询
        if (ObjectUtil.isNotNull(clientProvider)) {
            ClientConfig config = clientProvider.findByClientId(clientId);
            if (ObjectUtil.isNotNull(config)) {
                return translate(config);
            }
        }
        // yml 兼底路线（v1.3）：SPI 未实现或未命中时回退官方 config.clients
        // （官方 default 实证：从 yml 绑定的 clients Map 读取）
        return SaOAuth2DataLoader.super.getClientModel(clientId);
    }

    /**
     * 自定义 OpenId 生成（DB 随机串路线——Provider 实现时透传，否则走默认 hash）。
     *
     * @param clientId 客户端 ID
     * @param loginId  用户 ID
     * @return OpenId
     */
    @Override
    public String getOpenid(String clientId, Object loginId) {
        if (ObjectUtil.isNull(clientProvider)) {
            return SaOAuth2DataLoader.super.getOpenid(clientId, loginId);
        }
        Long userId = parseUserId(loginId);
        if (ObjectUtil.isNotNull(userId)) {
            String custom = clientProvider.getOpenid(clientId, userId);
            if (StrUtil.isNotBlank(custom)) {
                return custom;
            }
        }
        return SaOAuth2DataLoader.super.getOpenid(clientId, loginId);
    }

    /**
     * 自定义 UnionId 生成。
     *
     * @param subjectId 主体 ID
     * @param loginId   用户 ID
     * @return UnionId
     */
    @Override
    public String getUnionid(String subjectId, Object loginId) {
        if (ObjectUtil.isNull(clientProvider)) {
            return SaOAuth2DataLoader.super.getUnionid(subjectId, loginId);
        }
        Long userId = parseUserId(loginId);
        if (ObjectUtil.isNotNull(userId)) {
            String custom = clientProvider.getUnionid(subjectId, userId);
            if (StrUtil.isNotBlank(custom)) {
                return custom;
            }
        }
        return SaOAuth2DataLoader.super.getUnionid(subjectId, loginId);
    }

    /**
     * ClientConfig → SaClientModel 全量转译（SaClientModel 不外泄的桥内操作）。
     *
     * @param config scorpio record
     * @return Sa-Token 模型
     */
    private SaClientModel translate(ClientConfig config) {
        SaClientModel model = new SaClientModel();
        model.setClientId(config.clientId());
        model.setClientSecret(config.clientSecret());
        if (StrUtil.isNotBlank(config.subjectId())) {
            model.setSubjectId(config.subjectId());
        }
        model.setAllowGrantTypes(new java.util.ArrayList<>(config.allowGrantTypes()));
        model.setContractScopes(new java.util.ArrayList<>(config.contractScopes()));
        model.setAllowRedirectUris(new java.util.ArrayList<>(config.allowRedirectUris()));
        model.setAccessTokenTimeout(config.accessTokenTimeout());
        // ---- 18 号 v1.1 补桥（SaClientModel 1.46 字段面精确对齐） ----
        // trusted：组件模型无对应（scorpio 自有语义——由 ScorpioPasswordGrantHandler
        //          经 AuthClientProvider 直读 ClientConfig 校验，不经组件模型）
        // allowPlatforms：组件模型无对应（scorpio 自有语义——由 SocialGrantHandler
        //          直读 ClientConfig 校验平台白名单，不经组件模型）
        // refresh-token 有效期（-1 = 不设置走组件默认——SaClientModel 构造实证超时字段无默认初始化）
        if (config.refreshTokenTimeout() > 0) {
            model.setRefreshTokenTimeout(config.refreshTokenTimeout());
        }
        // client_credentials 模式 token 有效期
        if (config.clientTokenTimeout() > 0) {
            model.setClientTokenTimeout(config.clientTokenTimeout());
        }
        // 刷新时是否生成新 refresh-token（null 走组件默认）
        if (ObjectUtil.isNotNull(config.isNewRefresh())) {
            model.setIsNewRefresh(config.isNewRefresh());
        }
        return model;
    }

    /**
     * 安全解析 userId（loginId 可能是复合串或纯 Long）。
     *
     * @param loginId Sa-Token loginId
     * @return userId；解析失败返回 null
     */
    @Nullable
    private Long parseUserId(Object loginId) {
        try {
            String s = String.valueOf(loginId);
            if (s.contains("-")) {
                return com.lvpb.scorpio.framework.auth.session.CompositeLoginId.parseUserId(s);
            }
            return Long.valueOf(s);
        } catch (Exception e) {
            return null;
        }
    }
}
