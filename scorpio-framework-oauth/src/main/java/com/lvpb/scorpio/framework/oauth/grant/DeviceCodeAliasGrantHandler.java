package com.lvpb.scorpio.framework.oauth.grant;

import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.oauth2.data.model.AccessTokenModel;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import com.lvpb.scorpio.framework.oauth.constant.OauthGrantTypes;
import java.util.List;
import org.jspecify.annotations.NonNull;

/**
 * 兼容短名 {@code grant_type=device_code}（与 RFC URN 共用同一实现）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class DeviceCodeAliasGrantHandler implements SaOAuth2GrantTypeHandlerInterface {

    private final @NonNull DeviceCodeGrantHandler delegate;

    public DeviceCodeAliasGrantHandler(@NonNull DeviceCodeGrantHandler delegate) {
        this.delegate = delegate;
    }

    @Override
    public String getHandlerGrantType() {
        return OauthGrantTypes.DEVICE_CODE_SHORT;
    }

    @Override
    public AccessTokenModel getAccessToken(SaRequest request, String clientId, List<String> scopes) {
        return delegate.getAccessToken(request, clientId, scopes);
    }
}
