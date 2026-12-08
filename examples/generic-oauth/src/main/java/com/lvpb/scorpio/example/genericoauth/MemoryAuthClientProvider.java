package com.lvpb.scorpio.example.genericoauth;

import cn.dev33.satoken.oauth2.data.loader.SaOAuth2DataLoader;
import cn.dev33.satoken.oauth2.data.model.loader.SaClientModel;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 内存客户端（官方 {@link SaOAuth2DataLoader}）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class MemoryAuthClientProvider implements SaOAuth2DataLoader {

    @Override
    public @Nullable SaClientModel getClientModel(String clientId) {
        if (!"demo-client".equals(clientId)) {
            return null;
        }
        return new SaClientModel()
                .setClientId("demo-client")
                .setClientSecret("demo-secret")
                .setSubjectId("demo-subject")
                .addAllowGrantTypes(
                        OauthGrantTypes.CLIENT_CREDENTIALS,
                        OauthGrantTypes.PASSWORD)
                .addContractScopes("openid", "profile")
                .addAllowRedirectUris("http://127.0.0.1/cb")
                .setAccessTokenTimeout(7200L)
                .setClientTokenTimeout(7200L);
    }
}
