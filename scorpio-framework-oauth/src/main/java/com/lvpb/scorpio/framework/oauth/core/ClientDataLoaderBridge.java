package com.lvpb.scorpio.framework.oauth.core;

import cn.dev33.satoken.oauth2.data.loader.SaOAuth2DataLoader;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.oauth.spi.AuthClientProvider;
import com.lvpb.scorpio.framework.oauth.spi.ClientConfig;
import org.jspecify.annotations.Nullable;

/**
 * {@link AuthClientProvider} → {@link SaClientModel}；SPI 未命中时回退官方 yml clients。
 *
 * @author lvpb
 * @since 2026-12-05
 */
public class ClientDataLoaderBridge implements SaOAuth2DataLoader {

    private final @Nullable AuthClientProvider clientProvider;

    public ClientDataLoaderBridge(@Nullable AuthClientProvider clientProvider) {
        this.clientProvider = clientProvider;
    }

    @Override
    @Nullable
    public SaClientModel getClientModel(String clientId) {
        if (ObjectUtil.isNotNull(clientProvider)) {
            ClientConfig config = clientProvider.findByClientId(clientId);
            if (ObjectUtil.isNotNull(config)) {
                return translate(config);
            }
        }
        return SaOAuth2DataLoader.super.getClientModel(clientId);
    }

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
        if (config.refreshTokenTimeout() > 0) {
            model.setRefreshTokenTimeout(config.refreshTokenTimeout());
        }
        if (config.clientTokenTimeout() > 0) {
            model.setClientTokenTimeout(config.clientTokenTimeout());
        }
        if (ObjectUtil.isNotNull(config.isNewRefresh())) {
            model.setIsNewRefresh(config.isNewRefresh());
        }
        return model;
    }

    @Nullable
    private Long parseUserId(Object loginId) {
        try {
            return Long.valueOf(String.valueOf(loginId));
        } catch (Exception e) {
            return null;
        }
    }
}
